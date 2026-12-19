package com.mahmoud.flousy;

import java.util.*;

/**
 * Recognises SMS sender names of banks and payment networks in Egypt.
 * Bank SMS come from a short name (e.g. "CIB", "NBE"), not a phone number.
 * The user can add or remove senders in the app, and any sender whose message matched
 * a known bank format is trusted automatically, so this list does not need to be perfect.
 */
public final class Banks {
	private Banks() { }

	/** Sender names, upper-case, letters and digits only. Matched exactly or as a prefix. */
	static final String[] KNOWN = {
		// public banks
		"NBE", "ALAHLY", "AHLY", "NBEGYPT", "BANQUEMISR", "BANKMISR", "BMISR", "BM", "BDC", "BANQUEDUCAIRO", "BANKDUCAIRO",
		"AGRIBANK", "PBDAC", "EDBE", "IDB", "HDB", "HDBANK", "UB", "UNITEDBANK", "EBE", "EXPORTBANK",
		// private and foreign banks
		"CIB", "CIBEG", "QNB", "QNBAA", "QNBALAHLI", "AAIB", "HSBC", "HSBCEG", "ADIB", "ADIBEG", "ALEXBANK", "BANKALEX",
		"CAE", "CAEGYPT", "CREDITAGRICOLE", "FAB", "FABMISR", "ENBD", "EMIRATESNBD", "AIBANK", "SAIB", "ABK", "ABKEGYPT",
		"AUB", "AUBEGYPT", "ARABBANK", "MASHREQ", "EGBANK", "EGB", "SCB", "SUEZCANAL", "ALBARAKA", "BARAKA",
		"FAISAL", "FAISALBANK", "FIBE", "KFH", "KFHEGYPT", "NBK", "NBKEGYPT", "ADCB", "ADCBEG", "MIDB", "CITI",
		"ARABINVESTMENTBANK", "AIB", "NXT", "ABC", "ABCBANK", "BLOM", "ATTIJARI", "ATTIJARIWAFA", "MISRBANK",
		// payment networks and bank wallets
		"INSTAPAY", "IPN", "MEEZA", "CIBWALLET", "BMWALLET", "NBEWALLET",
	};

	static String clean(String sender) {
		return sender == null ? "" : sender.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
	}

	/** Phone numbers (personal messages) are never treated as banks. */
	static boolean looksLikePhone(String sender) {
		return sender == null || sender.replaceAll("[^0-9]", "").length() >= 7;
	}

	public static boolean isKnown(String sender) {
		if (looksLikePhone(sender)) return false;
		String c = clean(sender);
		if (c.isEmpty()) return false;
		for (String k : KNOWN) {
			if (c.equals(k)) return true;
			if (k.length() >= 3 && c.startsWith(k)) return true;
		}
		return false;
	}
}
