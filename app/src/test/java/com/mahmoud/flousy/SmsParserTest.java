package com.mahmoud.flousy;

import static org.junit.Assert.*;
import org.junit.Test;
import java.text.SimpleDateFormat;
import java.util.*;

public class SmsParserTest {
	static final String ATM = "تم سحب مبلغ  EGP 500.00  من بطاقة الخصم المباشر المنتهية بـ **1234 من    BANK ATM CAIRO في 30/11/26 09:05 ، الرصيد المتاح EGP 10000.00";
	static final String IPN_OUT = "يرجى العلم انه تم تنفيذ تحويل لحظي بمبلغ 500.00 جم من حسابك المنتهي بـ ********5678 برقم مرجعي ab12cd34 بتاريخ 18-12-2026 20:27 للمزيد، برجاء الاتصال بـ 19666 ";
	static final String IPN_IN = "يرجى العلم انه تم تنفيذ تحويل لحظي بمبلغ 100.00 جم إلى حسابك المنتهي بـ ********5678 من احمد محمد علي برقم مرجعي ef56ab78 بتاريخ 15-12-2026 00:01 للمزيد، برجاء الاتصال بـ 19666";
	static final String UBER = "تم خصم مبلغ  EGP 179.95 من بطاقة الخصم المباشر المنتهية بـ **1234 عند Uber في 12/12/26 11:58 ، الرصيد المتاح 2000.00 EGP";
	static final String UBER_HOLD = "تم خصم مبلغ  EGP 5.00 من بطاقة الخصم المباشر المنتهية بـ **1234 عند Uber في 12/12/26 11:24 ، الرصيد المتاح 2179.95 EGP";
	static final String UBER_BACK = "تم اضافة المعاملة من Uber بقيمة 5.00 EGP إلى بطاقتك المنتهية بـ **1234 . الرصيد المتاح EGP 2184.95";
	static final String OTP = "كود التفعيل الخاص بك هو 4821";

	final SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm");

	@Test public void atmWithdrawal() {
		SmsParser.Txn t = SmsParser.parse(ATM, 0);
		assertEquals(SmsParser.Type.DEBIT, t.type);
		assertEquals(500.0, t.amount, 0.001);
		assertEquals("BANK ATM CAIRO", t.party);
		assertEquals("2026-11-30 09:05", f.format(new Date(t.timeMs)));
	}

	@Test public void instantTransferOut() {
		SmsParser.Txn t = SmsParser.parse(IPN_OUT, 0);
		assertEquals(SmsParser.Type.DEBIT, t.type);
		assertEquals(500.0, t.amount, 0.001);
		assertEquals("ab12cd34", t.ref);
		assertEquals("2026-12-18 20:27", f.format(new Date(t.timeMs)));
	}

	@Test public void instantTransferIn() {
		SmsParser.Txn t = SmsParser.parse(IPN_IN, 0);
		assertEquals(SmsParser.Type.CREDIT, t.type);
		assertEquals(100.0, t.amount, 0.001);
		assertEquals("احمد محمد علي", t.party);
	}

	@Test public void cardPurchase() {
		SmsParser.Txn t = SmsParser.parse(UBER, 0);
		assertEquals("Uber", t.party);
		assertEquals(179.95, t.amount, 0.001);
	}

	@Test public void ignoresOtp() {
		assertNull(SmsParser.parse(OTP, 0));
		assertFalse(SmsParser.looksLikeUnknownMoney(OTP));
	}

	@Test public void unknownMoneyFormatFlagged() {
		assertTrue(SmsParser.looksLikeUnknownMoney("تم شحن رصيد بقيمة 50 جم لخطك"));
		assertFalse(SmsParser.looksLikeUnknownMoney(UBER));
	}

	static final String CIB_PAY = "تم خصم EGP 230.00 من بطاقة الخصم المباشر # **1234 باستخدام CIB Pay عند SAMI ABD EL في 08/12/26 20:42الرصيد المتاح EGP10000.00";
	static final String CIB_PAY_2 = "تم خصم EGP 157.00 من بطاقة الخصم المباشر # **1234 باستخدام CIB Pay عند EL SHOP في 05/12/26 22:46الرصيد المتاح EGP9000.00";
	static final String IPN_EN_IN = "Kindly Note your ACC ending***001 was credited with IPN for EGP 1059.54 on26/12/03 from AHMED MOHAMED ALI Ref. No. 11112222";
	static final String IPN_EN_OUT = "Kindly Note your ACC ending***001 was debited with IPN for EGP 75.00 on26/12/04 to SARA ALI Ref. No. 33334444";
	static final String AD = "عميل البنك العزيز، احصل على عائد 40% على الشهادة بالجنيه المصري. اضغط هنا https://example.eg/x";

	@Test public void cibPayPurchase() {
		SmsParser.Txn t = SmsParser.parse(CIB_PAY, 0);
		assertEquals(SmsParser.Type.DEBIT, t.type);
		assertEquals(230.0, t.amount, 0.001);
		assertEquals("SAMI ABD EL", t.party);
		assertEquals("2026-12-08 20:42", f.format(new Date(t.timeMs)));
		assertEquals("EL SHOP", SmsParser.parse(CIB_PAY_2, 0).party);
	}

	@Test public void englishInstantTransfers() throws Exception {
		long recv = f.parse("2026-12-03 18:16").getTime();
		SmsParser.Txn in = SmsParser.parse(IPN_EN_IN, recv);
		assertEquals(SmsParser.Type.CREDIT, in.type);
		assertEquals(1059.54, in.amount, 0.001);
		assertEquals("AHMED MOHAMED ALI", in.party);
		assertEquals("2026-12-03 18:16", f.format(new Date(in.timeMs)));
		SmsParser.Txn out = SmsParser.parse(IPN_EN_OUT, recv);
		assertEquals(SmsParser.Type.DEBIT, out.type);
		assertEquals("SARA ALI", out.party);
	}

	@Test public void adsWithLinksAreNotUnclassified() {
		assertNull(SmsParser.parse(AD, 0));
		assertFalse(SmsParser.looksLikeUnknownMoney(AD));
	}

	@Test public void holdAndReturnCancelEachOther() throws Exception {
		long recv = f.parse("2026-12-12 11:25").getTime();
		List<SmsParser.Txn> l = new ArrayList<>();
		for (String s : new String[]{ATM, IPN_OUT, IPN_IN, UBER, UBER_HOLD, UBER_BACK})
			l.add(SmsParser.parse(s, recv));
		assertEquals(new HashSet<>(Arrays.asList(4, 5)), SmsParser.cancelledPairs(l));
	}
}
