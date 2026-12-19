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

	private Db(Context c) { super(c, "flousy.db", null, 1); }

	@Override public void onCreate(SQLiteDatabase db) {
		db.execSQL("CREATE TABLE txns (id INTEGER PRIMARY KEY, body_key TEXT UNIQUE, type TEXT, amount REAL, party TEXT, time INTEGER, ref TEXT)");
		db.execSQL("CREATE TABLE unknown (id INTEGER PRIMARY KEY, body_key TEXT UNIQUE, body TEXT, time INTEGER)");
		db.execSQL("CREATE TABLE aliases (raw TEXT PRIMARY KEY, name TEXT)");
	}

	@Override public void onUpgrade(SQLiteDatabase db, int o, int n) { }

	static String key(String body) {
		try {
			byte[] h = MessageDigest.getInstance("SHA-1").digest(SmsParser.normalize(body).getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder();
			for (byte b : h) sb.append(String.format("%02x", b));
			return sb.toString();
		} catch (Exception e) { return String.valueOf(body.hashCode()); }
	}

	/** Parses one SMS and stores it. Same message twice is stored once. */
	public void addSms(String body, long receivedMs) {
		if (body == null) return;
		SmsParser.Txn t = SmsParser.parse(body, receivedMs);
		ContentValues v = new ContentValues();
		v.put("body_key", key(body));
		if (t != null) {
			v.put("type", t.type.name());
			v.put("amount", t.amount);
			v.put("party", t.party);
			v.put("time", t.timeMs);
			v.put("ref", t.ref);
			getWritableDatabase().insertWithOnConflict("txns", null, v, SQLiteDatabase.CONFLICT_IGNORE);
		} else if (SmsParser.looksLikeUnknownMoney(body)) {
			v.put("body", body);
			v.put("time", receivedMs);
			getWritableDatabase().insertWithOnConflict("unknown", null, v, SQLiteDatabase.CONFLICT_IGNORE);
		}
	}

	public List<SmsParser.Txn> allTxns() {
		List<SmsParser.Txn> out = new ArrayList<>();
		try (Cursor c = getReadableDatabase().rawQuery("SELECT type, amount, party, time, ref FROM txns ORDER BY time", null)) {
			while (c.moveToNext())
				out.add(new SmsParser.Txn(SmsParser.Type.valueOf(c.getString(0)), c.getDouble(1), c.getString(2), c.getLong(3), c.getString(4)));
		}
		return out;
	}

	/** Returns [time, body] pairs of money messages the parser did not understand, newest first. */
	public List<String[]> unknown() {
		List<String[]> out = new ArrayList<>();
		try (Cursor c = getReadableDatabase().rawQuery("SELECT time, body FROM unknown ORDER BY time DESC", null)) {
			while (c.moveToNext()) out.add(new String[]{String.valueOf(c.getLong(0)), c.getString(1)});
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
}
