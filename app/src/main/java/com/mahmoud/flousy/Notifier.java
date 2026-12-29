package com.mahmoud.flousy;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.Locale;
import java.util.Map;

/** Shows a small notification for each new bank transaction. Built on the phone; nothing is sent anywhere. */
public final class Notifier {
	static final String CHANNEL = "transactions";

	private Notifier() { }

	static void ensureChannel(Context c) {
		NotificationManager nm = c.getSystemService(NotificationManager.class);
		if (nm.getNotificationChannel(CHANNEL) == null) {
			NotificationChannel ch = new NotificationChannel(CHANNEL, "العمليات البنكية", NotificationManager.IMPORTANCE_DEFAULT);
			ch.setDescription("إشعار مع كل خصم أو إيداع");
			nm.createNotificationChannel(ch);
		}
	}

	public static void show(Context c, SmsParser.Txn t) {
		if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
		ensureChannel(c);

		Map<String, String> alias = Db.get(c).aliases();
		String party = alias.containsKey(t.party) ? alias.get(t.party) : t.party;
		String amount = String.format(Locale.US, "%,.2f ج.م", t.amount);
		boolean in = t.type != SmsParser.Type.DEBIT;
		String text;
		switch (t.type) {
			case CREDIT: text = "اتودعلك · من " + party; break;
			case REFUND: text = "رجعلك · من " + party; break;
			default: text = "اتخصم · " + party; break;
		}
		// "+123.00 ج.م" in green for money in, "-123.00 ج.م" in red for money out.
		// \u200E keeps the sign in front of the number inside Arabic text.
		android.text.SpannableString title = new android.text.SpannableString("\u200E" + (in ? "+" : "-") + amount);
		title.setSpan(new android.text.style.ForegroundColorSpan(in ? 0xFF2EB872 : 0xFFE5484D), 0, title.length(), 0);
		title.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, title.length(), 0);

		Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
		PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

		Notification n = new Notification.Builder(c, CHANNEL)
			.setSmallIcon(R.drawable.ic_notification)
			.setContentTitle(title)
			.setContentText(text)
			.setColor(in ? 0xFF2EB872 : 0xFFE5484D)
			.setContentIntent(pi)
			.setAutoCancel(true)
			.build();
		c.getSystemService(NotificationManager.class).notify((int) (t.timeMs ^ Double.doubleToLongBits(t.amount)), n);
	}
}
