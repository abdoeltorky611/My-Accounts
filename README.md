# My Accounts

تطبيق أندرويد صغير بيلف نسخة الويب من تطبيق **My Accounts** جوه WebView.

## تحميل التطبيق

**[تحميل أحدث نسخة APK](https://github.com/abdoeltorky611/My-Accounts/releases/latest/download/app-debug.apk)**

## التركيب على الموبايل

1. افتح رابط التحميل من موبايلك.
2. لو المتصفح قال إن الملف ممكن يكون خطر، اختار «تحميل على أي حال» (Download anyway).
3. افتح الملف اللي اتحمّل.
4. لو ظهر «التثبيت من مصدر غير معروف»، اختار «الإعدادات» واسمح للمتصفح اللي فتح الملف إنه يثبّت تطبيقات، وبعدين ارجع واضغط «تثبيت».

التطبيق مش منشور على Google Play، وموقّع بمفتاح ثابت للتطبيق نفسه. المفتاح ده محفوظ في إعدادات الريبو (Secrets) وبيستخدمه البناء كل مرة، عشان النسخة الجديدة تتحمّل فوق القديمة من غير ما تمسح بياناتك. لو المفتاح ضاع، مش هينفع تعمل تحديث فوق التسطيبة القديمة، فلازم يتحفظ في مكان آمن.

## إزاي بيشتغل

التطبيق شايل نسخة من صفحة التطبيق جوّاه، وبيفتحها من الموبايل نفسه على العنوان ده:

https://abdoeltorky611.github.io/my-accounts-preview/

- أول فتح مابيستناش نت: الصفحة بتتقرا من جوه التطبيق، فبتفتح على طول وبتشتغل من غير إنترنت.
- العنوان بيفضل هو هو، عشان كده البيانات المحفوظة (localStorage و IndexedDB) بتفضل في مكانها وبتتفتح زي ما هي. مفيش أي تغيير في العنوان يعني مفيش مسح للبيانات.
- بعد أول رسم للصفحة، التطبيق بيجيب النسخة المنشورة من النت في الخلفية، ولو لقاها مختلفة بيحفظها. النسخة الجديدة بتتطبق في الفتحة اللي بعدها، مش في نص الجلسة.
- لو مفيش نت، أو النسخة المحفوظة اتلفت، بيرجع للنسخة اللي جوه الـ APK.
- الـ APK بيتبني بنسخة الصفحة اللي كانت منشورة وقت البناء، وبيتسجل هاش النسخة دي في `app/src/main/assets/index.sha256`.

يعني التحديثات اللي بتنزل على GitHub Pages بتوصل للتطبيق المسطّب من غير APK جديد، متأخرة فتحة واحدة.

## بياناتك

الحسابات والإعدادات محفوظة على الموبايل نفسه (localStorage و IndexedDB)، مش على أي سيرفر. مسح بيانات التطبيق من إعدادات الأندرويد بيمسح الحسابات، فخُد نسخة احتياطية من جوه التطبيق قبل أي حاجة زي كده.

## الربط مع التطبيق (JS bridge)

التطبيق بيعرّف للصفحة كائن اسمه `window.MyAccountsNative`. كل الدوال بترجّع على طول ومش بترمي أي استثناء.

```js
MyAccountsNative.version();     // "1"
MyAccountsNative.deviceInfo();  // '{"sdkInt":36,"release":"16","manufacturer":"...","model":"...","brand":"...","package":"com.abdo.myaccounts"}'

MyAccountsNative.shareImage(dataUrl, "receipt.png");  // شيت المشاركة
MyAccountsNative.saveImage(dataUrl, "receipt.png");   // الصور: Pictures/My Accounts
MyAccountsNative.saveFile(dataUrl, "backup.json");    // التنزيلات: Download/My Accounts
MyAccountsNative.copyText("نص");                       // نسخ للنظام clipboard
MyAccountsNative.reportProblem("saveFile", "سبب");     // تبلّغ الصفحة عن فشل حصل عندها
```

- التلاتة بياخدوا data URL كامل بالـ mime prefix، وبيرجّعوا `true` لو الطلب اتقبل، و`false` لو اترفض قبل ما يبدأ (مش data URL، أو أكبر من الحد، أو الصفحة مش صفحة التطبيق). الرفض بيتبعت كمان على الحدث بالسبب.
- الحد: 4,000,000 حرف للصور والمشاركة، و12,000,000 حرف للملفات. لو الصورة أكبر من كده، رسالة الخطأ بتقول العدد الحقيقي: `payload too large: 5234567 characters (limit 4000000)`. الحل في الصفحة إنها تصغّر الصورة قبل الإرسال، مش إن التطبيق يستقبل أكبر.
- النتيجة النهائية بترجع بعدين على الحدث `myaccounts-native-result`، والـ `detail` فيه:

| الحقل | معناه |
| --- | --- |
| `action` | `shareImage` أو `saveImage` أو `saveFile` |
| `ok` | `true` يعني اتنفذت فعلًا |
| `uri` | مكان الملف (`content://...`) لما يكون معروف |
| `error` | سبب الفشل، بالشكل `java.lang.ClassName: message` |
| `via` | المسار اللي اتنفذ: `mediastore` أو `legacy` أو `cache-share` أو `chooser` |
| `warning` | موجود لما `via` يساوي `cache-share`: سبب فشل الحفظ في المعرض |
| `path` | المسار اللي المفروض يكون فيه الملف، مثل `Download/My Accounts/myaccounts-backup-2026-12-22.json` |
| `action` | اسم الدالة اللي اتنفذت: `saveImage` للصور و`saveFile` للملفات و`copyText` للنسخ، فالرسالة تتبع الاسم مش الحالة |
| `size` | بايتات الملف المحفوظ، وللنسخ عدد الحروف |

```js
window.addEventListener("myaccounts-native-result", function (e) {
  // e.detail = { action: "saveImage", ok: true, via: "mediastore", uri: "content://..." }
});
```

ونفس الكائن بيتحط في `window.__myAccountsNativeResult`، ولو فيه `window.onMyAccountsNativeResult` هيتنادى برضه.

الحفظ مش بيقول «تم» غير بعد ما يقرا السجل اللي اتكتب فعلًا ويتأكد إن الاسم والحجم مطابقين وإن `IS_PENDING` اتقفل، وكمان بيدوّر على الملف باسمه جوه المجموعة عشان يتأكد إنه ظاهر زي أي تطبيق تاني شايفه. لو أي خطوة فشلت، بيجرّب المسار من غير فولدر (`Download` بدل `Download/My Accounts`، و`Pictures` بدل `Pictures/My Accounts`)، وبعدين بيرجع للكاش. رسالة الخطأ بتبدأ باسم الخطوة: `insert:` أو `write:` أو `finalize:` أو `verify:` أو `legacy:` أو `cache:`.

النسخ (`copyText`) بيحط النص في clipboard النظام ويقراه تاني، و`ok` بيبقى true بس لو النص اللي في الـ clipboard مطابق لللي اتبعت. والطول الحقيقي في `size`.

ولو حصل خطأ في الصفحة نفسها قبل ما تنادي التطبيق، تقدر تبعته بـ `MyAccountsNative.reportProblem(action, message)`.

`ok: true` مع `via: "mediastore"` أو `"legacy"` معناها الصورة في المعرض فعلًا. `via: "cache-share"` معناها إن الحفظ في المعرض فشل، فالملف اتحفظ مؤقتًا في كاش التطبيق وشيت المشاركة اتفتح، والسبب في `warning`. المشاركة نفسها مفيش تأكيد إن حد اختار تطبيق.

الحفظ بيستخدم MediaStore على أندرويد 10+ (بـ `VOLUME_EXTERNAL_PRIMARY` و`IS_PENDING`)، وعلى 7–9 بيطلب صلاحية التخزين مرة واحدة. الصور المؤقتة بتتنضف لوحدها بعد ساعة.

## البناء

- `package`: `com.abdo.myaccounts`
- `minSdk 24` · `targetSdk 34` · `versionName 1.7`
- كل push على `main` بيبني APK على GitHub Actions، بيرفعها كـ artifact وبيحدّث release باسم `latest`.
- التوقيع: `KEYSTORE_B64` و`KEYSTORE_PASSWORD` في إعدادات الريبو. من غيرهم البناء بيشتغل بس بمفتاح مؤقت ومش هيعمل تحديث فوق تسطيب قديم.
- البناء بيجيب `index.html` والأيقونات من الموقع المنشور ويحطها في `app/src/main/assets` قبل البناء، وبيكتب هاش الصفحة في `index.sha256`.
- البناء محليًا: `gradle assembleDebug` (لو ملفات `assets` مش موجودة، التطبيق هيشتغل من النت زي الأول).
