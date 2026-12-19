package com.mahmoud.flousy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Android calls this the moment an SMS arrives. Bank messages are parsed and saved locally. */
public class SmsReceiver extends BroadcastReceiver {
	public static final String UPDATED = "com.mahmoud.flousy.UPDATED";

	@Override public void onReceive(Context ctx, Intent intent) {
		if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
		SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
		if (parts == null || parts.length == 0) return;
		// A long SMS arrives in several parts; join them back into one message.
		String sender = parts[0] != null ? parts[0].getOriginatingAddress() : "";
		StringBuilder body = new StringBuilder();
		for (SmsMessage p : parts) if (p != null && p.getMessageBody() != null) body.append(p.getMessageBody());
		PendingResult pending = goAsync();
		new Thread(() -> {
			try {
				Db db = Db.get(ctx);
				SmsParser.Txn t = db.addSms(body.toString(), sender, System.currentTimeMillis());
				if (t != null && db.shouldNotify(t)) Notifier.show(ctx, t);
				ctx.sendBroadcast(new Intent(UPDATED).setPackage(ctx.getPackageName()));
			} finally { pending.finish(); }
		}).start();
	}
}
