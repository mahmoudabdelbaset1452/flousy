package com.mahmoud.flousy;

import java.util.*;
import java.util.regex.*;
import java.text.*;

public class SmsParser {
	public enum Type { DEBIT, CREDIT, REFUND }

	public static class Txn {
		public final Type type; public final double amount; public final String party;
		public final long timeMs; public final String ref;
		Txn(Type t, double a, String p, long ms, String r) { type=t; amount=a; party=p; timeMs=ms; ref=r; }
		public String toString() {
			return type + " | " + amount + " | " + party + " | " + new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(timeMs)) + (ref!=null?" | ref "+ref:"");
		}
	}

	static final String AMT = "([\\d,]+(?:\\.\\d+)?)";
	static final String CUR = "(?:EGP|جم|ج\\.م|جنيه)";

	// card purchase / ATM withdrawal: "تم خصم|سحب مبلغ EGP 179.95 من بطاقة ... **1234 عند|من Uber في 12/12/26 11:58"
	static final Pattern CARD_DEBIT = Pattern.compile(
		"تم (?:خصم|سحب) مبلغ\\s*" + CUR + "?\\s*" + AMT + "\\s*" + CUR + "?.*?\\*+\\d{4}\\s+(?:عند|من)\\s+(.+?)\\s+في\\s+(\\d{1,2}/\\d{1,2}/\\d{2,4})\\s+(\\d{1,2}:\\d{2})");
	// instant transfer out: "تحويل لحظي بمبلغ 500.00 جم من حسابك ... برقم مرجعي X بتاريخ 18-12-2026 20:27"
	static final Pattern IPN_OUT = Pattern.compile(
		"تحويل لحظي بمبلغ\\s*" + AMT + "\\s*" + CUR + "\\s*من حسابك.*?(?:الى\\s+(.+?)\\s+)?برقم مرجعي\\s*(\\w+)\\s*بتاريخ\\s*(\\d{1,2}-\\d{1,2}-\\d{4})\\s+(\\d{1,2}:\\d{2})");
	// instant transfer in: "... بمبلغ 100.00 جم الى حسابك ... من NAME برقم مرجعي X بتاريخ ..."
	static final Pattern IPN_IN = Pattern.compile(
		"تحويل لحظي بمبلغ\\s*" + AMT + "\\s*" + CUR + "\\s*الى حسابك.*?من\\s+(.+?)\\s+برقم مرجعي\\s*(\\w+)\\s*بتاريخ\\s*(\\d{1,2}-\\d{1,2}-\\d{4})\\s+(\\d{1,2}:\\d{2})");
	// refund / reversal: "تم اضافة المعاملة من Uber بقيمة 5.00 EGP الى بطاقتك"
	static final Pattern REFUND = Pattern.compile(
		"تم اضافة المعاملة من\\s+(.+?)\\s+بقيمة\\s*" + CUR + "?\\s*" + AMT);

	public static String normalize(String s) {
		return s.replace('أ','ا').replace('إ','ا').replace('آ','ا').replace("\u0640","")
			.replaceAll("[\\u064B-\\u0652]", "").replaceAll("\\s+", " ").trim();
	}

	static double amt(String s) { return Double.parseDouble(s.replace(",", "")); }

	static long time(String d, String t, String fmt, long fallback) {
		try { SimpleDateFormat f = new SimpleDateFormat(fmt + " HH:mm"); f.setLenient(false); return f.parse(d + " " + t).getTime(); }
		catch (Exception e) { return fallback; }
	}

	/** Returns null if the SMS is not a money transaction we understand. */
	public static Txn parse(String body, long receivedMs) {
		String s = normalize(body);
		Matcher m;
		if ((m = CARD_DEBIT.matcher(s)).find()) {
			String fmt = m.group(3).length() > 8 ? "dd/MM/yyyy" : "dd/MM/yy";
			return new Txn(Type.DEBIT, amt(m.group(1)), m.group(2).trim(), time(m.group(3), m.group(4), fmt, receivedMs), null);
		}
		if ((m = IPN_IN.matcher(s)).find())
			return new Txn(Type.CREDIT, amt(m.group(1)), m.group(2).trim(), time(m.group(4), m.group(5), "dd-MM-yyyy", receivedMs), m.group(3));
		if ((m = IPN_OUT.matcher(s)).find()) {
			String to = m.group(2) != null ? m.group(2).trim() : "تحويل لحظي (InstaPay)";
			return new Txn(Type.DEBIT, amt(m.group(1)), to, time(m.group(4), m.group(5), "dd-MM-yyyy", receivedMs), m.group(3));
		}
		if ((m = REFUND.matcher(s)).find())
			return new Txn(Type.REFUND, amt(m.group(2)), m.group(1).trim(), receivedMs, null);
		return null;
	}

	static final Pattern MONEY_HINT = Pattern.compile("(?:EGP|جم|ج\\.م|جنيه)");
	static final Pattern OTP_HINT = Pattern.compile("(?i)(?:كود|رمز|OTP|code|كلمة المرور|password)");

	/** True for SMS that mention money but did not match any known format (shown as "unclassified"). */
	public static boolean looksLikeUnknownMoney(String body) {
		String s = normalize(body);
		return MONEY_HINT.matcher(s).find() && s.matches(".*\\d.*") && !OTP_HINT.matcher(s).find() && parse(body, 0) == null;
	}

	/** Marks debit+refund pairs (same party, same amount, refund within 48h after) as cancelled. */
	public static Set<Integer> cancelledPairs(List<Txn> txns) {
		Set<Integer> out = new HashSet<>();
		for (int i = 0; i < txns.size(); i++) {
			Txn r = txns.get(i);
			if (r.type != Type.REFUND) continue;
			int best = -1;
			for (int j = 0; j < txns.size(); j++) {
				Txn d = txns.get(j);
				if (out.contains(j) || d.type != Type.DEBIT) continue;
				if (!d.party.equalsIgnoreCase(r.party) || Math.abs(d.amount - r.amount) > 0.001) continue;
				long gap = r.timeMs - d.timeMs;
				if (gap < -5*60_000L || gap > 48*3600_000L) continue;
				if (best < 0 || d.timeMs > txns.get(best).timeMs) best = j;
			}
			if (best >= 0) { out.add(i); out.add(best); }
		}
		return out;
	}
}
