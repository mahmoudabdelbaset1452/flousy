package com.mahmoud.flousy;

import java.util.*;

/**
 * Recognises SMS sender names of banks operating in Egypt.
 * Bank SMS come from a short name (e.g. "CIB", "BanK-AlAhly"), not a phone number.
 * Any sender whose message matched a known bank format is also trusted automatically.
 */
public final class Banks {
	private Banks() { }

	/** Short codes: matched when the sender is exactly this, or starts with it (e.g. "QNB-AA"). */
	static final String[] CODES = {
		"NBE", "BM", "BDC", "ABE", "IDB", "HDB", "EBE", "UB", "EALB", "NSB",
		"CIB", "QNB", "AAIB", "HSBC", "CAE", "FAB", "ENBD", "ADIB", "ADCB", "FIBE", "KFH", "NBK", "ABK",
		"AUB", "SAIB", "SCB", "EGB", "AIB", "NXT", "MIDB", "CITI", "ABC", "IPN",
	};

	/** Longer names: matched anywhere inside the sender (e.g. "BanK-AlAhly" contains "ALAHLY"). */
	static final String[] NAMES = {
		// any sender that calls itself a bank
		"BANK", "BANQUE",
		// public banks
		"ALAHLY", "AHLY", "NATIONALBANK", "BANQUEMISR", "BANKMISR", "BMISR", "MISRBANK",
		"BANQUEDUCAIRO", "BANKDUCAIRO", "CAIROBANK", "AGRIBANK", "AGRICULTURAL", "PBDAC",
		"HDBANK", "EXPORTDEV", "UNITEDBANK", "INDUSTRIALDEV", "LANDBANK", 
		// private and foreign banks
		"CIBEG", "QNBAA", "QNBALAHLI", "ALEXBANK", "BANKALEX", "CREDITAGRICOLE", "EMIRATESNBD",
		"FABMISR", "ABUDHABI", "BARAKA", "FAISAL", "MASHREQ", "ARABBANK", "ARABAFRICAN",
		"ARABINTERNATIONAL", "ARABINVESTMENT", "SUEZCANAL", "EGBANK", "EGYPTIANGULF", "ATTIJARI",
		"CITIBANK", "AIBANK", "BANKNXT", "HSBCEG", "ADIBEG", "AUBEGYPT", "NBKEGYPT", "ABKEGYPT",
		// bank payment networks and wallets
		"INSTAPAY", "MEEZA",
	};

	static String clean(String sender) {
		return sender == null ? "" : sender.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
	}

	/** Phone numbers and short service numbers (personal or company messages) are never banks. */
	static boolean looksLikePhone(String sender) {
		if (sender == null) return true;
		String letters = sender.replaceAll("[^A-Za-z]", "");
		return letters.isEmpty();
	}

	public static boolean isKnown(String sender) {
		if (looksLikePhone(sender)) return false;
		String c = clean(sender);
		for (String k : CODES) if (c.equals(k) || (k.length() >= 3 && c.startsWith(k))) return true;
		for (String n : NAMES) if (c.contains(n)) return true;
		return false;
	}
}
