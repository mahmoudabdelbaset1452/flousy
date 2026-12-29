package com.mahmoud.flousy;

import java.util.*;
import java.util.regex.*;
import java.text.*;

public class SmsParser {
	public enum Type { DEBIT, CREDIT, REFUND }

	public static class Txn {
		public final Type type; public final double amount; public final String party;
		public final long timeMs; public final String ref;
		/** true when only the generic fallback understood it (less certain than a known bank format). */
		public final boolean generic;
		/** Who sent the SMS (e.g. "CIB"); filled in by the caller. */
		public String sender;
		Txn(Type t, double a, String p, long ms, String r) { this(t, a, p, ms, r, false); }
		Txn(Type t, double a, String p, long ms, String r, boolean g) { type=t; amount=a; party=p; timeMs=ms; ref=r; generic=g; }
		public String toString() {
			return type + " | " + amount + " | " + party + " | " + new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(timeMs)) + (ref!=null?" | ref "+ref:"") + (generic?" | generic":"");
		}
	}

	static final String AMT = "([\\d,]+(?:\\.\\d+)?)";
	static final String CUR = "(?:EGP|جم|ج\\.م|جنيه)";
	static final String TIME = "(\\d{1,2}:\\d{2})";

	// card purchase / ATM withdrawal / CIB Pay, e.g.
	// "تم خصم|سحب مبلغ EGP 179.95 من بطاقة ... **1234 عند|من Uber في 12/12/26 11:58"
	// "تم خصم EGP 230.00 من بطاقة ... # **1234 باستخدام CIB Pay عند SHOP في 08/12/26 20:42الرصيد ..."
	static final Pattern CARD_DEBIT = Pattern.compile(
		"تم (?:خصم|سحب)(?: مبلغ)?\\s*" + CUR + "?\\s*" + AMT + "\\s*" + CUR + "?.*?(?:\\*+\\d{4}|\\d{4}\\*+).*?\\s(?:عند|من)\\s+(.+?)\\s+في\\s+(\\d{1,2}/\\d{1,2}/\\d{2,4})\\s*" + TIME);
	// English instant transfer: "your ACC ending***001 was credited|debited with IPN for EGP 1059.54 on26/12/03 from|to NAME Ref. No. 123"
	static final Pattern IPN_EN = Pattern.compile(
		"(?i)was (credited|debited) with IPN for\\s*EGP\\s*" + AMT + "\\s*on\\s*(\\d{2}/\\d{1,2}/\\d{1,2})(?:\\s+(?:from|to)\\s+(.+?))?\\s+Ref\\.?\\s*No\\.?\\s*(\\w+)");
	// instant transfer out: "تحويل لحظي بمبلغ 500.00 جم من حسابك ... برقم مرجعي X بتاريخ 18-12-2026 20:27"
	static final Pattern IPN_OUT = Pattern.compile(
		"تحويل لحظي بمبلغ\\s*" + AMT + "\\s*" + CUR + "\\s*من حسابك.*?(?:الى\\s+(.+?)\\s+)?برقم مرجعي\\s*(\\w+)\\s*بتاريخ\\s*(\\d{1,4}-\\d{1,2}-\\d{1,4})\\s+" + TIME);
	// instant transfer in: "... بمبلغ 100.00 جم الى حسابك ... من NAME برقم مرجعي X بتاريخ ..."
	static final Pattern IPN_IN = Pattern.compile(
		"تحويل لحظي بمبلغ\\s*" + AMT + "\\s*" + CUR + "\\s*الى حسابك.*?من\\s+(.+?)\\s+برقم مرجعي\\s*(\\w+)\\s*بتاريخ\\s*(\\d{1,4}-\\d{1,2}-\\d{1,4})\\s+" + TIME);
	// refund / reversal: "تم اضافة المعاملة من Uber بقيمة 5.00 EGP الى بطاقتك"
	static final Pattern REFUND = Pattern.compile(
		"تم اضافة المعاملة من\\s+(.+?)\\s+بقيمة\\s*" + CUR + "?\\s*" + AMT);

	// ---- generic fallback for other banks' wording ----
	// The currency must stand on its own: "جم" inside a word like "جميع" is not money.
	static final Pattern G_AMOUNT = Pattern.compile("(?:" + CUR + "\\s*" + AMT + "|" + AMT + "\\s*" + CUR + "(?![\\u0621-\\u064A]))");
	static final Pattern G_DONE = Pattern.compile("(?i)(?:(?:^|\\s)تم\\s|\\bwas\\b|\\bhas been\\b|\\bsuccessful|بنجاح)");
	static final Pattern G_DEBIT = Pattern.compile("(?i)(?:خصم|سحب|شراء|سداد|دفع|debited|withdraw|purchase|spent|paid|charged)");
	static final Pattern G_CREDIT = Pattern.compile("(?i)(?:ايداع|اضافة|الى حسابك|لحسابك|credited|deposit|received|refund|مرتجع|استرداد|رد مبلغ)");
	static final Pattern G_PARTY = Pattern.compile("(?i)(?:^|\\s)(?:عند|لدى|at|from|to|من|الى)\\s+(.{2,40}?)(?=\\s+(?:في|on|بتاريخ|برقم|Ref|ref|الرصيد|Avl|Available|via)\\b|\\s*[،,.]|$)");
	static final Pattern G_PARTY_SKIP = Pattern.compile("(?i)^(?:بطاقة|بطاقتك|حساب|حسابك|الحساب|رصيد|your|card|acc|account|\\*|\\d)");

	public static String normalize(String s) {
		return s.replace('أ','ا').replace('إ','ا').replace('آ','ا').replace("\u0640","")
			.replaceAll("[\\u064B-\\u0652]", "").replaceAll("\\s+", " ").trim();
	}

	/** Time of day of the received SMS, used when the message itself only has a date. */
	static String clock(long ms) { return ms > 0 ? new SimpleDateFormat("HH:mm").format(new Date(ms)) : "12:00"; }

	static double amt(String s) { return Double.parseDouble(s.replace(",", "")); }

	static long time(String d, String t, String fmt, long fallback) {
		try { SimpleDateFormat f = new SimpleDateFormat(fmt + " HH:mm"); f.setLenient(false); return f.parse(d + " " + t).getTime(); }
		catch (Exception e) { return fallback; }
	}

	/** Date written as 2026-11-29, 29-11-2026, 29/11/2026 or 29/11/26. */
	static long anyDate(String d, String t, long fallback) {
		String x = d.replace('/', '-');
		String[] p = x.split("-");
		String fmt = p[0].length() == 4 ? "yyyy-MM-dd" : (p[2].length() == 4 ? "dd-MM-yyyy" : "dd-MM-yy");
		return time(x, t, fmt, fallback);
	}

	static final Pattern G_DATE = Pattern.compile("(\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})");
	static final Pattern G_TIME = Pattern.compile(TIME);

	/** A payment that did not happen (declined card, not enough balance). Never counted. */
	static final Pattern DECLINED = Pattern.compile("(?i)(?:رفض|مرفوض|عدم كفاية|لم تتم|فشل|declined|rejected|insufficient|failed|unsuccessful)");

	/** Returns null if the SMS is not a money transaction we understand. */
	public static Txn parse(String body, long receivedMs) {
		String s = normalize(body);
		if (DECLINED.matcher(s).find()) return null;
		Matcher m;
		if ((m = CARD_DEBIT.matcher(s)).find())
			return new Txn(Type.DEBIT, amt(m.group(1)), m.group(2).trim(), anyDate(m.group(3), m.group(4), receivedMs), null);
		if ((m = IPN_IN.matcher(s)).find())
			return new Txn(Type.CREDIT, amt(m.group(1)), m.group(2).trim(), anyDate(m.group(4), m.group(5), receivedMs), m.group(3));
		if ((m = IPN_OUT.matcher(s)).find()) {
			String to = m.group(2) != null ? m.group(2).trim() : "تحويل لحظي (InstaPay)";
			return new Txn(Type.DEBIT, amt(m.group(1)), to, anyDate(m.group(4), m.group(5), receivedMs), m.group(3));
		}
		if ((m = IPN_EN.matcher(s)).find()) {
			boolean in = m.group(1).equalsIgnoreCase("credited");
			String who = m.group(4) != null ? m.group(4).trim() : "تحويل لحظي (InstaPay)";
			return new Txn(in ? Type.CREDIT : Type.DEBIT, amt(m.group(2)), who, time(m.group(3), clock(receivedMs), "yy/MM/dd", receivedMs), m.group(5));
		}
		if ((m = REFUND.matcher(s)).find())
			return new Txn(Type.REFUND, amt(m.group(2)), m.group(1).trim(), receivedMs, null);
		return parseGeneric(s, receivedMs);
	}

	/**
	 * Best-effort reading of bank wording we have no sample for. Needs a finished action
	 * ("تم", "was", "successful"), a debit or credit word, and an amount with currency.
	 * Ads (links, percentages) and OTP messages are rejected.
	 */
	static Txn parseGeneric(String s, long receivedMs) {
		if (LINK_HINT.matcher(s).find() || OTP_HINT.matcher(s).find() || s.contains("%")) return null;
		if (!G_DONE.matcher(s).find()) return null;
		Matcher a = G_AMOUNT.matcher(s);
		if (!a.find()) return null;
		double amount = amt(a.group(1) != null ? a.group(1) : a.group(2));
		Matcher d = G_DEBIT.matcher(s), c = G_CREDIT.matcher(s);
		int di = d.find() ? d.start() : Integer.MAX_VALUE, ci = c.find() ? c.start() : Integer.MAX_VALUE;
		if (di == Integer.MAX_VALUE && ci == Integer.MAX_VALUE) return null;
		Type type = ci < di ? Type.CREDIT : Type.DEBIT;

		String party = null;
		Matcher p = G_PARTY.matcher(s);
		while (p.find()) {
			String cand = p.group(1).trim();
			if (!G_PARTY_SKIP.matcher(cand).find() && !G_AMOUNT.matcher(cand).find()) { party = cand; break; }
		}
		if (party == null) party = "غير محدد";

		long when = receivedMs;
		Matcher dt = G_DATE.matcher(s);
		if (dt.find()) {
			Matcher tm = G_TIME.matcher(s);
			when = anyDate(dt.group(1), tm.find() ? tm.group(1) : clock(receivedMs), receivedMs);
		}
		return new Txn(type, amount, party, when, null, true);
	}

	static final Pattern LINK_HINT = Pattern.compile("(?i)(?:https?://|www\\.|bit\\.ly|\\.com\\b|\\.eg\\b)");
	static final Pattern OTP_HINT = Pattern.compile("(?i)(?:كود|رمز|OTP|code|كلمة المرور|password)");

	/**
	 * True for SMS that look like a real, finished transaction (an amount with its currency and a
	 * word such as "تم" or "was") but did not match any rule. Ads (links, percentages), OTPs and
	 * declined payments are never shown.
	 */
	public static boolean looksLikeUnknownMoney(String body) {
		String s = normalize(body);
		if (!G_AMOUNT.matcher(s).find() || !G_DONE.matcher(s).find()) return false;
		if (s.contains("%") || OTP_HINT.matcher(s).find() || LINK_HINT.matcher(s).find() || DECLINED.matcher(s).find()) return false;
		return parse(body, 0) == null;
	}

	/**
	 * Same payment reported twice: e.g. an instalment app and the bank both send an SMS for one
	 * payment. Two debits of the same amount, from different senders, within 10 minutes of each
	 * other are one payment. The bank's message is kept (known bank format first, then a sender on
	 * the bank list); the other is skipped. If both look equally like the bank, both are kept.
	 */
	public static Set<Integer> duplicates(List<Txn> txns) {
		Set<Integer> out = new HashSet<>();
		for (int i = 0; i < txns.size(); i++) {
			Txn a = txns.get(i);
			if (a.type != Type.DEBIT || out.contains(i)) continue;
			for (int j = i + 1; j < txns.size(); j++) {
				Txn b = txns.get(j);
				if (b.type != Type.DEBIT || out.contains(j)) continue;
				if (Math.abs(a.amount - b.amount) > 0.001 || Math.abs(a.timeMs - b.timeMs) > 10 * 60_000L) continue;
				if (a.sender != null && a.sender.equals(b.sender)) continue;
				int sa = bankScore(a), sb = bankScore(b);
				if (sa == sb) continue;
				out.add(sa < sb ? i : j);
				if (sa < sb) break;
			}
		}
		return out;
	}

	static int bankScore(Txn t) { return (t.generic ? 0 : 2) + (Banks.isKnown(t.sender) ? 1 : 0); }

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
