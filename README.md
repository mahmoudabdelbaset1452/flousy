# فلوسي · Flousy

تطبيق Android بيقرا رسايل البنك (SMS) على موبايلك ويحسبلك اتخصم منك كام واتودعلك كام، ومقسّم على كل جهة (Uber، ماكينة الصرف، التحويلات اللحظية…).

**كل حاجة بتحصل على موبايلك بس.** التطبيق ملوش صلاحية إنترنت أصلاً، فمستحيل رسايلك تخرج برا الموبايل.

*English summary at the bottom.*

---

## بيعمل إيه

- أول ما تفتحه بيقرا رسايل البنك القديمة، وبعد كده بيسجّل أي رسالة جديدة أول ما توصل، حتى لو التطبيق مقفول.
- إجمالي **اللي اتخصم** و**اللي اتودع** في كل شهر، وتقدر تتنقل بين الشهور.
- كارت لكل جهة فيه إجماليها، ولما تدوس عليه تشوف عملياتها مترتبة بالتاريخ (الأحدث فوق).
- ضغطة طويلة على أي جهة تغيّر اسمها. ولو ادّيت جهتين نفس الاسم بيتدمجوا.
- الخصم المؤقت اللي بيرجع على طول (زي الـ 5 ج بتوع Uber) بيتلغي مع رجوعه ومبيتحسبش.
- أي رسالة فيها فلوس والتطبيق مفهمهاش بتظهر في قسم لوحدها، عشان تعرف إن فيه شكل رسالة جديد محتاج يتضاف.

## الخصوصية: إزاي تتأكد بنفسك

1. افتح [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml). هتلاقي صلاحيتين بس: `READ_SMS` و`RECEIVE_SMS`، ومفيش `INTERNET`.
2. على الموبايل: الإعدادات ← التطبيقات ← فلوسي ← الصلاحيات. مش هتلاقي إنترنت.
3. البيانات متخزنة في قاعدة بيانات جوه التطبيق بس، والنسخ الاحتياطي متقفل (`allowBackup="false"`).

## التسطيب

1. ادخل على صفحة **[Releases](../../releases/latest)** ونزّل `Flousy.apk`.
2. افتح الملف من الموبايل. لو طلب منك، اسمح بالتسطيب من مصدر خارجي.
3. افتح التطبيق ووافق على صلاحية قراية الرسايل.

### لو Google منعت التسطيب أو الصلاحية

ده طبيعي مع أي تطبيق بيقرا رسايل وجاي من برا Google Play، ومش معناه إن فيه مشكلة في التطبيق:

- **"App blocked to protect your device":** افتح Play Store، وبعدين صورتك، وبعدين Play Protect، وبعدين ⚙️، واقفل *Scan apps with Play Protect*. سطّب التطبيق، **وارجع شغّل الحماية تاني على طول**.
- **"App was denied access to SMS":** افتح الإعدادات، وبعدين التطبيقات، وبعدين فلوسي، ودوس ⋮ فوق واختار *Allow restricted settings*. ارجع للتطبيق ووافق على الصلاحية.

> **ملاحظة:** النسخة اللي في Releases ممضية بمفتاح صاحب الـ repository. لو عاوز نسختك تبقى ممضية بمفتاحك إنت، اعمل Fork واتبع الخطوات اللي جاية.

## اعمل نسختك بنفسك

1. اعمل **Fork** للـ repository ده.
2. من تبويب **Actions** شغّل workflow اسمه **Build APK**، وهيطلعلك `Flousy.apk` في Releases بتاعتك.
3. *(اختياري، بس مهم عشان التحديثات)* من غير مفتاح خاص بيك، كل بناء بيتمضي بمفتاح مختلف، فالتحديث مش هيتنزل فوق النسخة القديمة. اعمل مفتاح مرة واحدة بالأمر ده:
   ```bash
   keytool -genkeypair -keystore flousy.keystore -storetype PKCS12 -alias flousy -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Flousy"
   base64 -w0 flousy.keystore   # انسخ الناتج
   ```
   وبعد كده من Settings ← Secrets and variables ← Actions ضيف السرّين دول:
   - `KEYSTORE_BASE64`: الناتج بتاع base64
   - `KEYSTORE_PASSWORD`: الباسورد اللي اخترته

   **متحطّش ملف المفتاح نفسه جوه الكود أبداً.**

## البنوك المدعومة حالياً

القواعد اتعملت على رسايل بالعربي من الأشكال دي:

| النوع | مثال (بيانات وهمية) |
|---|---|
| شراء بالكارت | `تم خصم مبلغ EGP 179.95 من بطاقة الخصم المباشر المنتهية بـ **1234 عند Uber في 12/12/26 11:58` |
| سحب من ماكينة | `تم سحب مبلغ EGP 500.00 من بطاقة الخصم المباشر المنتهية بـ **1234 من BANK ATM في 30/11/26 09:05` |
| تحويل لحظي طالع | `تم تنفيذ تحويل لحظي بمبلغ 500.00 جم من حسابك المنتهي بـ ****5678 برقم مرجعي ab12 بتاريخ 18-12-2026 20:27` |
| تحويل لحظي داخل | `تم تنفيذ تحويل لحظي بمبلغ 100.00 جم إلى حسابك المنتهي بـ ****5678 من احمد محمد برقم مرجعي ef56 بتاريخ 15-12-2026 00:01` |
| دفع CIB Pay | `تم خصم EGP 230.00 من بطاقة الخصم المباشر # **1234 باستخدام CIB Pay عند SHOP في 08/12/26 20:42` |
| تحويل لحظي بالإنجليزي | `your ACC ending***001 was credited with IPN for EGP 1059.54 on26/12/03 from AHMED ALI Ref. No. 1111` |
| مرتجع | `تم اضافة المعاملة من Uber بقيمة 5.00 EGP إلى بطاقتك المنتهية بـ **1234` |

### عاوز تضيف بنكك؟

1. القواعد كلها في [`SmsParser.java`](app/src/main/java/com/mahmoud/flousy/SmsParser.java)، وهي regex، يعني نمط بيوصف شكل الرسالة.
2. ضيف مثال لرسالة بنكك في [`SmsParserTest.java`](app/src/test/java/com/mahmoud/flousy/SmsParserTest.java)، **بعد ما تشيل منها أرقامك الحقيقية**.
3. افتح Pull Request. الاختبارات بتشتغل لوحدها مع كل بناء.

## حدود التطبيق

- Android بس. الآيفون مش بيسمح لأي تطبيق يقرا الرسايل.
- مش موجود على Google Play، لأن Google بتقيّد صلاحية قراية الرسايل في المتجر.
- بعض أنظمة الموبايلات (زي ColorOS وMIUI) ممكن توقف التطبيق وهو في الخلفية. لو ده حصل، التطبيق بيقرا الرسايل اللي فاتته أول ما تفتحه، فمفيش حاجة بتضيع.

---

## English summary

Flousy is a small Android app that reads your bank SMS **on the device** and shows how much was debited/credited per month, grouped by merchant. It has **no INTERNET permission**, so your messages cannot leave the phone. Plain Java, Android framework only, no third-party libraries. Grab the APK from Releases, or fork and let GitHub Actions build your own (add `KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` secrets for a stable signing key). New bank formats are welcome: add a regex in `SmsParser.java` and an anonymised sample in `SmsParserTest.java`.

## License

MIT, see [LICENSE](LICENSE).
