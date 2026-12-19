package com.mahmoud.flousy;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Local-only storage. Nothing here ever leaves the phone (the app has no internet permission). */
public class Db extends SQLiteOpenHelper {
	private static Db instance;

	public static synchronized Db get(Context c) {
		if (instance == null) instance = new Db(c.getApplicationContext());
		return instance;
	}

	private Db(Context c) { super(c, "flousy.db", null, 2); }

	@Override public void onCreate(SQLiteDatabase db) {
		createMessageTables(db);
		db.execSQL("CREATE TABLE aliases (raw TEXT PRIMARY KEY, name TEXT)");
		db.execSQL("CREATE TABLE senders (sender TEXT PRIMARY KEY, allowed INTEGER)");
	}

	static void createMessageTables(SQLiteDatabase db) {
		db.execSQL("CREATE TABLE txns (id INTEGER PRIMARY KEY, body_key TEXT UNIQUE, sender TEXT, type TEXT, amount REAL, party TEXT, time INTEGER, ref TEXT, generic INTEGER)");
		db.execSQL("CREATE TABLE unknown (id INTEGER PRIMARY KEY, body_key TEXT UNIQUE, sender TEXT, body TEXT, time INTEGER)");
	}

	@Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
		if (from < 2) {
			// v1 did not keep the sender. Messages are re-read from the inbox on next open; names the user set are kept.
			db.execSQL("DROP TABLE IF EXISTS txns");
			db.execSQL("DROP TABLE IF EXISTS unknown");
			createMessageTables(db);
			db.execSQL("CREATE TABLE IF NOT EXISTS senders (sender TEXT PRIMARY KEY, allowed INTEGER)");
		}
	}

	static String key(String body) {
		try {
			byte[] h = MessageDigest.getInstance("SHA-1").digest(SmsParser.normalize(body).getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder();
			for (byte b : h) sb.append(String.format("%02x", b));
			return sb.toString();
		} catch (Exception e) { return String.valueOf(body.hashCode()); }
	}

	/** Parses one SMS and stores it. Same message twice is stored once. Returns the transaction if it is new. */
	public SmsParser.Txn addSms(String body, String sender, long receivedMs) {
		if (body == null) return null;
		if (sender == null) sender = "";
		SmsParser.Txn t = SmsParser.parse(body, receivedMs);
		ContentValues v = new ContentValues();
		v.put("body_key", key(body));
		v.put("sender", sender);
		if (t != null) {
			v.put("type", t.type.name());
			v.put("amount", t.amount);
			v.put("party", t.party);
			v.put("time", t.timeMs);
			v.put("ref", t.ref);
			v.put("generic", t.generic ? 1 : 0);
			t.sender = sender;
			long row = getWritableDatabase().insertWithOnConflict("txns", null, v, SQLiteDatabase.CONFLICT_IGNORE);
			return row == -1 ? null : t;
		} else if (SmsParser.looksLikeUnknownMoney(body)) {
			v.put("body", body);
			v.put("time", receivedMs);
			getWritableDatabase().insertWithOnConflict("unknown", null, v, SQLiteDatabase.CONFLICT_IGNORE);
		}
		return null;
	}

	/** True if a just-saved transaction came from a bank and is not a second copy of a payment already counted. */
	public boolean shouldNotify(SmsParser.Txn t) {
		List<SmsParser.Txn> all = allTxns();
		Set<String> banks = bankSenders(all);
		if (!banks.contains(t.sender)) return false;
		List<SmsParser.Txn> fromBanks = new ArrayList<>();
		for (SmsParser.Txn x : all) if (banks.contains(x.sender)) fromBanks.add(x);
		Set<Integer> skip = SmsParser.duplicates(fromBanks);
		for (int i = 0; i < fromBanks.size(); i++) {
			SmsParser.Txn x = fromBanks.get(i);
			if (x.timeMs == t.timeMs && Math.abs(x.amount - t.amount) < 0.001 && t.sender.equals(x.sender) && x.party.equals(t.party))
				return !skip.contains(i);
		}
		return true;
	}

	public List<SmsParser.Txn> allTxns() {
		List<SmsParser.Txn> out = new ArrayList<>();
		try (Cursor c = getReadableDatabase().rawQuery("SELECT type, amount, party, time, ref, generic, sender FROM txns ORDER BY time", null)) {
			while (c.moveToNext()) {
				SmsParser.Txn t = new SmsParser.Txn(SmsParser.Type.valueOf(c.getString(0)), c.getDouble(1), c.getString(2), c.getLong(3), c.getString(4), c.getInt(5) == 1);
				t.sender = c.getString(6);
				out.add(t);
			}
		}
		return out;
	}

	/** Returns [time, body, sender] of money messages no rule understood, newest first. */
	public List<String[]> unknown() {
		List<String[]> out = new ArrayList<>();
		try (Cursor c = getReadableDatabase().rawQuery("SELECT time, body, sender FROM unknown ORDER BY time DESC", null)) {
			while (c.moveToNext()) out.add(new String[]{String.valueOf(c.getLong(0)), c.getString(1), c.getString(2)});
		}
		return out;
	}

	public Map<String, String> aliases() {
		Map<String, String> out = new HashMap<>();
		try (Cursor c = getReadableDatabase().rawQuery("SELECT raw, name FROM aliases", null)) {
			while (c.moveToNext()) out.put(c.getString(0), c.getString(1));
		}
		return out;
	}

	public void setAlias(String raw, String name) {
		if (name == null || name.trim().isEmpty() || name.trim().equals(raw)) {
			getWritableDatabase().delete("aliases", "raw = ?", new String[]{raw});
			return;
		}
		ContentValues v = new ContentValues();
		v.put("raw", raw);
		v.put("name", name.trim());
		getWritableDatabase().insertWithOnConflict("aliases", null, v, SQLiteDatabase.CONFLICT_REPLACE);
	}

	/** Senders the user turned on (true) or off (false) by hand. */
	public Map<String, Boolean> senderChoices() {
		Map<String, Boolean> out = new HashMap<>();
		try (Cursor c = getReadableDatabase().rawQuery("SELECT sender, allowed FROM senders", null)) {
			while (c.moveToNext()) out.put(c.getString(0), c.getInt(1) == 1);
		}
		return out;
	}

	public void setSenderAllowed(String sender, boolean allowed) {
		ContentValues v = new ContentValues();
		v.put("sender", sender);
		v.put("allowed", allowed ? 1 : 0);
		getWritableDatabase().insertWithOnConflict("senders", null, v, SQLiteDatabase.CONFLICT_REPLACE);
	}

	/**
	 * Which senders count as banks: the user's own choice first, then the built-in bank list,
	 * then any sender that sent at least one message in a known bank format.
	 */
	public Set<String> bankSenders(List<SmsParser.Txn> txns) {
		Map<String, Boolean> choice = senderChoices();
		Set<String> auto = new HashSet<>();
		for (SmsParser.Txn t : txns) if (!t.generic && !Banks.looksLikePhone(t.sender)) auto.add(t.sender);
		Set<String> all = new HashSet<>(auto);
		for (SmsParser.Txn t : txns) all.add(t.sender);
		for (String[] u : unknown()) all.add(u[2]);
		all.addAll(choice.keySet());
		Set<String> out = new HashSet<>();
		for (String s : all) {
			Boolean c = choice.get(s);
			if (c != null ? c : (Banks.isKnown(s) || auto.contains(s))) out.add(s);
		}
		return out;
	}

	/** Every sender that sent a money-like message, for the picker. */
	public List<String> moneySenders(List<SmsParser.Txn> txns) {
		Set<String> all = new TreeSet<>();
		for (SmsParser.Txn t : txns) if (t.sender != null && !t.sender.isEmpty()) all.add(t.sender);
		for (String[] u : unknown()) if (u[2] != null && !u[2].isEmpty()) all.add(u[2]);
		return new ArrayList<>(all);
	}
}
