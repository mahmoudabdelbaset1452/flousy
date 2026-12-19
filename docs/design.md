# Flousy — design (approved 2026-12-19)

**Why:** track bank deposits/withdrawals from SMS like the "Say" app, without trusting a third party with SMS access.

**Goals:** read bank SMS live and from inbox; per-party groups with totals; month totals of spent/received; rows inside a group sorted by date (newest first); groups sorted by total.
**Non-goals:** cloud sync, accounts, Play Store, iPhone.
**Anti-goal:** any path for SMS data to leave the phone → no INTERNET permission.

**Approaches considered:** (a) native Android project built by GitHub Actions — chosen; (b) same project built locally in Android Studio — heavier setup for the user; (c) Flutter — no benefit, iOS cannot read SMS.

**Parsing rules (from the user's real SMS):** card debit/ATM (`تم خصم|سحب مبلغ ... **NNNN عند|من PARTY في dd/MM/yy HH:mm`), instant transfer out/in (`تحويل لحظي بمبلغ X جم من|الى حسابك ... برقم مرجعي REF بتاريخ dd-MM-yyyy HH:mm`), refund (`تم اضافة المعاملة من PARTY بقيمة X EGP`). A debit and a refund of the same party and amount within 48h cancel each other (Uber card checks). Unmatched refunds reduce that party's spend. Unrecognised money SMS are listed as "unclassified".

**Builder's calls:** Java + framework views only (no libraries); SQLite; a fixed signing key kept in GitHub Secrets (never committed) so updates keep data; repo is public with anonymised test samples; long-press a group to rename/merge.
