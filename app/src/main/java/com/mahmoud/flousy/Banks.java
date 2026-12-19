package com.mahmoud.flousy;

import java.util.*;

/**
 * Recognises SMS sender names of banks registered with the Central Bank of Egypt.
 * Bank SMS come from a short name (e.g. "CIB", "BanK-AlAhly"), not a phone number.
 *
 * Each row: the bank's name, then the names it may send SMS as (upper-case letters and digits).
 * Names of 4 characters or fewer must be the whole sender or its start ("QNB-AA");
 * longer names may appear anywhere in the sender ("BanK-AlAhly" contains "ALAHLY").
 * A sender with "BANK" or "BANQUE" in its name also counts.
 *
 * Sources: CBE register of banks, and Wikipedia "List of banks in Egypt" (2026).
 */
public final class Banks {
	private Banks() { }

	static final String[][] LIST = {
		// Egyptian banks
		{"البنك الأهلي المصري", "NBE", "ALAHLY", "AHLY", "NBEGYPT", "NATIONALBANK"},
		{"بنك مصر", "BM", "BANQUEMISR", "BANKMISR", "BMISR", "MISRBANK"},
		{"البنك التجاري الدولي CIB", "CIB", "CIBEG"},
		{"بنك التعمير والإسكان", "HDB", "HDBANK", "HOUSINGDEV"},
		{"بنك القاهرة", "BDC", "BANQUEDUCAIRO", "BANKDUCAIRO", "CAIROBANK"},
		{"بنك قناة السويس", "SCB", "SUEZCANAL"},
		{"البنك العربي الأفريقي الدولي", "AAIB", "ARABAFRICAN"},
		{"البنك الزراعي المصري", "ABE", "AGRIBANK", "AGRICULTURAL", "PBDAC"},
		{"البنك المصري لتنمية الصادرات", "EBE", "EBANK", "EXPORTDEV"},
		{"المصرف العربي الدولي", "AIB", "ARABINTERNATIONAL"},
		{"بنك فيصل الإسلامي المصري", "FIBE", "FAISAL"},
		{"البنك العقاري المصري العربي", "EALB", "ARABLAND", "LANDBANK"},
		{"بنك التنمية الصناعية", "IDB", "INDUSTRIALDEV"},
		{"المصرف المتحد", "UB", "UNITEDBANK"},
		{"بنك نكست (aiBANK سابقاً)", "NXT", "BANKNXT", "AIBANK"},
		{"البنك المصري الخليجي EG BANK", "EGB", "EGBANK", "EGYPTIANGULF"},
		{"ميد بنك", "MIDB", "MIDBANK"},
		{"وان بنك onebank", "ONEBANK"},
		// foreign and joint-venture banks
		{"بنك الإسكندرية", "ALEXBANK", "BANKALEX"},
		{"مصرف أبوظبي الإسلامي", "ADIB", "ADIBEG"},
		{"بنك أبوظبي التجاري", "ADCB", "ADCBEG"},
		{"بنك المشرق", "MASHREQ"},
		{"سيتي بنك", "CITI", "CITIBANK"},
		{"البنك الأهلي الكويتي", "ABK", "ABKEGYPT"},
		{"بنك الكويت الوطني", "NBK", "NBKEGYPT"},
		{"بنك قطر الوطني الأهلي QNB", "QNB", "QNBAA", "QNBALAHLI"},
		{"بنك الشركة المصرفية العربية الدولية SAIB", "SAIB", "SAIBBANK"},
		{"بنك كريدي أجريكول", "CAE", "CREDITAGRICOLE"},
		{"بنك المؤسسة العربية المصرفية ABC", "ABC", "BANKABC"},
		{"البنك العربي", "ARABBANK"},
		{"التجاري وفا بنك", "ATTIJARI"},
		{"بنك الإمارات دبي الوطني", "ENBD", "EMIRATESNBD"},
		{"بنك أبوظبي الأول FABMisr", "FAB", "FABMISR"},
		{"بنك HSBC مصر", "HSBC", "HSBCEG"},
		{"بنك البركة", "BARAKA", "ALBARAKA"},
		{"بيت التمويل الكويتي (الأهلي المتحد سابقاً)", "KFH", "KFHEGYPT", "AUB", "AHLIUNITED"},
		{"بنك ستاندرد تشارترد", "STANCHART", "STANDARDCHARTERED"},
		// specialised government banks
		{"بنك الاستثمار القومي", "NIB", "NATIONALINVESTMENT"},
		{"بنك ناصر الاجتماعي", "NSB", "NASSERBANK", "NASSERSOCIAL"},
		// bank payment networks
		{"InstaPay", "INSTAPAY", "IPN"},
		{"ميزة Meeza", "MEEZA"},
	};

	static String clean(String sender) {
		return sender == null ? "" : sender.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
	}

	/** Phone numbers and short service numbers (no letters at all) are never banks. */
	static boolean looksLikePhone(String sender) {
		return sender == null || sender.replaceAll("[^A-Za-z]", "").isEmpty();
	}

	/** The bank's name if the sender is a bank, otherwise null. */
	public static String bankName(String sender) {
		if (looksLikePhone(sender)) return null;
		String c = clean(sender);
		for (String[] row : LIST) {
			for (int i = 1; i < row.length; i++) {
				String k = row[i];
				boolean hit = k.length() <= 4 ? (c.equals(k) || (k.length() >= 3 && c.startsWith(k))) : c.contains(k);
				if (hit) return row[0];
			}
		}
		if (c.contains("BANK") || c.contains("BANQUE")) return sender.trim();
		return null;
	}

	public static boolean isKnown(String sender) { return bankName(sender) != null; }
}
