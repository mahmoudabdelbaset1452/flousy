package com.mahmoud.flousy;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
	static final int BG = 0xFF0F1115, CARD = 0xFF1A1D24, CARD2 = 0xFF22262F, TEXT = 0xFFE8EAED, MUTED = 0xFF9AA0A6,
		RED = 0xFFFF6B6B, GREEN = 0xFF4CD787, ACCENT = 0xFF8AB4F8;
	static final Locale AR = new Locale("ar", "EG");

	LinearLayout root;
	Calendar month = Calendar.getInstance();
	boolean showSpending = true;
	final Set<String> expanded = new HashSet<>();
	final Handler ui = new Handler(Looper.getMainLooper());

	final BroadcastReceiver updated = new BroadcastReceiver() {
		@Override public void onReceive(Context c, Intent i) { render(); }
	};

	@Override protected void onCreate(Bundle b) {
		super.onCreate(b);
		getWindow().setStatusBarColor(BG);
		getWindow().setNavigationBarColor(BG);
		ScrollView scroll = new ScrollView(this);
		scroll.setBackgroundColor(BG);
		scroll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
		root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setPadding(dp(16), dp(24), dp(16), dp(32));
		scroll.addView(root);
		setContentView(scroll);
		month.set(Calendar.DAY_OF_MONTH, 1);
	}

	@Override protected void onResume() {
		super.onResume();
		IntentFilter f = new IntentFilter(SmsReceiver.UPDATED);
		if (Build.VERSION.SDK_INT >= 33) registerReceiver(updated, f, Context.RECEIVER_NOT_EXPORTED);
		else registerReceiver(updated, f);
		if (hasSmsPermission()) { importInbox(); askNotificationsOnce(); } else renderPermissionScreen();
	}

	@Override protected void onPause() {
		super.onPause();
		unregisterReceiver(updated);
	}

	boolean hasSmsPermission() {
		return checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
			&& checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
	}

	@Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
		if (code == 2) return; // notification answer: nothing else to do
		if (hasSmsPermission()) { importInbox(); askNotificationsOnce(); } else renderPermissionScreen();
	}

	void renderPermissionScreen() {
		root.removeAllViews();
		root.addView(text("فلوسي", 26, TEXT, true));
		root.addView(space(16));
		root.addView(text("التطبيق محتاج يقرا رسايل الـ SMS عشان يطلّع منها عمليات البنك.\n\n"
			+ "التطبيق ملوش صلاحية إنترنت أصلاً، فالرسايل مستحيل تخرج من موبايلك.", 16, MUTED, false));
		root.addView(space(24));
		TextView btn = text("اسمح بقراية الرسايل", 17, BG, true);
		btn.setGravity(Gravity.CENTER);
		btn.setPadding(dp(16), dp(14), dp(16), dp(14));
		btn.setBackground(round(ACCENT, 14));
		btn.setOnClickListener(v -> requestPermissions(new String[]{Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS}, 1));
		root.addView(btn);
	}

	/** Asks once (Android 13+) for permission to show a notification on each new transaction. */
	void askNotificationsOnce() {
		if (Build.VERSION.SDK_INT < 33) return;
		if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
		android.content.SharedPreferences prefs = getSharedPreferences("flousy", MODE_PRIVATE);
		if (prefs.getBoolean("asked_notifications", false)) return;
		prefs.edit().putBoolean("asked_notifications", true).apply();
		requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
	}

	/** Reads the SMS inbox once (cheap; duplicates are skipped) so nothing is missed even if the app was closed. */
	void importInbox() {
		new Thread(() -> {
			Db db = Db.get(this);
			String[] cols = {Telephony.Sms.BODY, Telephony.Sms.ADDRESS, Telephony.Sms.DATE};
			try (Cursor c = getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, cols, null, null, Telephony.Sms.DATE + " ASC")) {
				if (c != null) while (c.moveToNext()) db.addSms(c.getString(0), c.getString(1), c.getLong(2));
			} catch (Exception ignored) { }
			ui.post(this::render);
		}).start();
	}

	static class Group {
		String name; final List<String> raws = new ArrayList<>(); double total; final List<SmsParser.Txn> rows = new ArrayList<>();
	}

	void render() {
		if (!hasSmsPermission()) { renderPermissionScreen(); return; }
		Db db = Db.get(this);
		List<SmsParser.Txn> all = db.allTxns();
		// Only messages from banks: drop everything else before any totals are worked out.
		Set<String> banks = db.bankSenders(all);
		List<SmsParser.Txn> fromBanks = new ArrayList<>();
		for (SmsParser.Txn t : all) if (banks.contains(t.sender)) fromBanks.add(t);
		List<String> pickerSenders = db.moneySenders(all);
		all = fromBanks;
		Set<Integer> cancelled = SmsParser.cancelledPairs(all);
		cancelled.addAll(SmsParser.duplicates(all)); // same payment reported by the bank and an app
		Map<String, String> alias = db.aliases();

		long start = month.getTimeInMillis();
		Calendar next = (Calendar) month.clone();
		next.add(Calendar.MONTH, 1);
		long end = next.getTimeInMillis();

		Map<String, Group> spend = new LinkedHashMap<>(), income = new LinkedHashMap<>();
		double spent = 0, received = 0;
		for (int i = 0; i < all.size(); i++) {
			SmsParser.Txn t = all.get(i);
			if (cancelled.contains(i) || t.timeMs < start || t.timeMs >= end) continue;
			String name = alias.containsKey(t.party) ? alias.get(t.party) : t.party;
			boolean isIncome = t.type == SmsParser.Type.CREDIT;
			double signed = t.type == SmsParser.Type.REFUND ? -t.amount : t.amount;
			Map<String, Group> target = isIncome ? income : spend;
			Group g = target.get(name);
			if (g == null) { g = new Group(); g.name = name; target.put(name, g); }
			if (!g.raws.contains(t.party)) g.raws.add(t.party);
			g.total += signed;
			g.rows.add(t);
			if (isIncome) received += t.amount; else spent += signed;
		}

		root.removeAllViews();
		root.addView(monthBar());
		root.addView(space(12));
		root.addView(summary(spent, received));
		root.addView(space(16));
		root.addView(tabs());
		root.addView(space(12));

		List<Group> groups = new ArrayList<>((showSpending ? spend : income).values());
		groups.sort((a, b) -> Double.compare(b.total, a.total));
		if (groups.isEmpty()) root.addView(text("مفيش عمليات في الشهر ده", 15, MUTED, false));
		for (Group g : groups) root.addView(groupCard(g, showSpending ? RED : GREEN));

		List<String[]> unknown = new ArrayList<>();
		for (String[] u : db.unknown()) {
			long t = Long.parseLong(u[0]);
			// Re-check with the current rules: messages a newer version understands drop off this list.
			if (t >= start && t < end && banks.contains(u[2]) && SmsParser.looksLikeUnknownMoney(u[1])) unknown.add(u);
		}
		if (!unknown.isEmpty()) {
			root.addView(space(20));
			root.addView(text("رسايل فيها فلوس ومتفهمتش (" + unknown.size() + ")", 15, MUTED, true));
			root.addView(text("من البنوك اللي بتتابعها بس. ابعتها عشان تتضاف لقواعد القراية", 12, MUTED, false));
			for (String[] u : unknown) {
				TextView tv = text(u[2] + " · " + fmtDate(Long.parseLong(u[0])) + "\n" + u[1], 13, TEXT, false);
				tv.setPadding(dp(12), dp(10), dp(12), dp(10));
				tv.setBackground(round(CARD, 12));
				tv.setTextIsSelectable(true);
				root.addView(space(8));
				root.addView(tv);
			}
		}

		root.addView(space(24));
		TextView pick = text("البنوك اللي بتابعها (" + banks.size() + ")", 15, ACCENT, true);
		pick.setGravity(Gravity.CENTER);
		pick.setPadding(dp(12), dp(12), dp(12), dp(12));
		pick.setBackground(round(CARD, 12));
		pick.setOnClickListener(v -> pickSenders(pickerSenders, banks));
		root.addView(pick);
	}

	/** Lets the user choose which senders count as banks. Only those messages are counted. */
	void pickSenders(List<String> senders, Set<String> current) {
		if (senders.isEmpty()) return;
		String[] names = senders.toArray(new String[0]);
		boolean[] checked = new boolean[names.length];
		for (int i = 0; i < names.length; i++) checked[i] = current.contains(names[i]);
		new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
			.setTitle("علّم على البنوك بس")
			.setMultiChoiceItems(names, checked, (d, i, on) -> checked[i] = on)
			.setPositiveButton("حفظ", (d, w) -> {
				Db db = Db.get(this);
				for (int i = 0; i < names.length; i++)
					if (checked[i] != current.contains(names[i])) db.setSenderAllowed(names[i], checked[i]);
				render();
			})
			.setNegativeButton("إلغاء", null)
			.show();
	}

	View monthBar() {
		LinearLayout bar = row();
		TextView prev = text("›", 28, ACCENT, true), nextB = text("‹", 28, ACCENT, true);
		prev.setPadding(dp(12), 0, dp(12), 0);
		nextB.setPadding(dp(12), 0, dp(12), 0);
		// Stop Android from mirroring the arrow glyphs in right-to-left text, so they point outwards.
		prev.setTextDirection(View.TEXT_DIRECTION_LTR);
		nextB.setTextDirection(View.TEXT_DIRECTION_LTR);
		// Right arrow goes to the newer month, left arrow to the older one.
		prev.setOnClickListener(v -> { month.add(Calendar.MONTH, 1); render(); });
		nextB.setOnClickListener(v -> { month.add(Calendar.MONTH, -1); render(); });
		TextView title = text(new SimpleDateFormat("MMMM yyyy", AR).format(month.getTime()), 20, TEXT, true);
		title.setGravity(Gravity.CENTER);
		bar.addView(prev);
		bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
		bar.addView(nextB);
		return bar;
	}

	View summary(double spent, double received) {
		LinearLayout card = row();
		card.setPadding(dp(16), dp(18), dp(16), dp(18));
		card.setBackground(round(CARD, 18));
		card.addView(stat("اتخصم", spent, RED), new LinearLayout.LayoutParams(0, -2, 1));
		card.addView(stat("اتودع", received, GREEN), new LinearLayout.LayoutParams(0, -2, 1));
		return card;
	}

	View stat(String label, double v, int color) {
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
		col.addView(text(label, 14, MUTED, false));
		// One line, shrinking for big numbers, so both totals sit on the same line.
		TextView amount = text(money(v), 22, color, true);
		amount.setMaxLines(1);
		amount.setGravity(Gravity.CENTER);
		amount.setAutoSizeTextTypeUniformWithConfiguration(12, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
		col.addView(amount, new LinearLayout.LayoutParams(-1, dp(34)));
		return col;
	}

	View tabs() {
		LinearLayout bar = row();
		bar.addView(tab("المصروفات", showSpending, () -> showSpending = true), new LinearLayout.LayoutParams(0, -2, 1));
		bar.addView(space(8));
		bar.addView(tab("الإيداعات", !showSpending, () -> showSpending = false), new LinearLayout.LayoutParams(0, -2, 1));
		return bar;
	}

	View tab(String label, boolean active, Runnable onTap) {
		TextView t = text(label, 15, active ? BG : TEXT, true);
		t.setGravity(Gravity.CENTER);
		t.setPadding(0, dp(10), 0, dp(10));
		t.setBackground(round(active ? ACCENT : CARD, 12));
		t.setOnClickListener(v -> { onTap.run(); render(); });
		return t;
	}

	View groupCard(Group g, int color) {
		LinearLayout card = new LinearLayout(this);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setPadding(dp(14), dp(12), dp(14), dp(12));
		card.setBackground(round(CARD, 14));
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.bottomMargin = dp(8);
		card.setLayoutParams(lp);

		LinearLayout head = row();
		LinearLayout names = new LinearLayout(this);
		names.setOrientation(LinearLayout.VERTICAL);
		names.addView(text(g.name, 16, TEXT, true));
		names.addView(text(g.rows.size() + " عملية", 12, MUTED, false));
		LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
		np.setMarginEnd(dp(12)); // gap between the name and the amount
		head.addView(names, np);
		head.addView(text(money(g.total), 16, color, true));
		card.addView(head);

		String k = (showSpending ? "s:" : "i:") + g.name;
		if (expanded.contains(k)) {
			List<SmsParser.Txn> rows = new ArrayList<>(g.rows);
			rows.sort((a, b) -> Long.compare(b.timeMs, a.timeMs)); // newest first
			for (SmsParser.Txn t : rows) {
				LinearLayout r = row();
				r.setPadding(dp(10), dp(8), dp(10), dp(8));
				r.setBackground(round(CARD2, 10));
				LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
				rp.topMargin = dp(6);
				String label = fmtDate(t.timeMs) + (t.type == SmsParser.Type.REFUND ? "  (مرتجع)" : "");
				r.addView(text(label, 13, MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
				boolean back = t.type == SmsParser.Type.REFUND;
				r.addView(text((back ? "+" : "") + money(t.amount), 13, back ? GREEN : TEXT, false));
				card.addView(r, rp);
			}
		}
		card.setOnClickListener(v -> { if (!expanded.remove(k)) expanded.add(k); render(); });
		card.setOnLongClickListener(v -> { rename(g); return true; });
		return card;
	}

	/** Long-press a group to give it a nicer name. Giving two groups the same name merges them. */
	void rename(Group g) {
		EditText in = new EditText(this);
		in.setText(g.name);
		in.setSelectAllOnFocus(true);
		new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
			.setTitle("اسم الجهة")
			.setMessage("الاسم في الرسالة: " + String.join("، ", g.raws))
			.setView(in)
			.setPositiveButton("حفظ", (d, w) -> {
				for (String raw : g.raws) Db.get(this).setAlias(raw, in.getText().toString());
				render();
			})
			.setNegativeButton("إلغاء", null)
			.show();
	}

	// ---- small view helpers ----
	TextView text(String s, int sp, int color, boolean bold) {
		TextView t = new TextView(this);
		t.setText(s);
		t.setTextSize(sp);
		t.setTextColor(color);
		if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
		return t;
	}

	LinearLayout row() {
		LinearLayout l = new LinearLayout(this);
		l.setOrientation(LinearLayout.HORIZONTAL);
		l.setGravity(Gravity.CENTER_VERTICAL);
		return l;
	}

	View space(int h) {
		View v = new View(this);
		v.setLayoutParams(new LinearLayout.LayoutParams(dp(h), dp(h)));
		return v;
	}

	GradientDrawable round(int color, int radiusDp) {
		GradientDrawable d = new GradientDrawable();
		d.setColor(color);
		d.setCornerRadius(dp(radiusDp));
		return d;
	}

	int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

	static String money(double v) { return String.format(Locale.US, "%,.2f ج.م", v); }

	static String fmtDate(long ms) { return new SimpleDateFormat("dd/MM/yyyy  HH:mm", Locale.US).format(new Date(ms)); }
}
