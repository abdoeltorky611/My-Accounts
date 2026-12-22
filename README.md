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

التطبيق مش شايل نسخة من الويب جوّاه، هو بيفتح العنوان ده:

https://abdoeltorky611.github.io/my-accounts-preview/

يعني أي تحديث ينزل على GitHub Pages بيظهر في التطبيق المسطّب لوحده، من غير ما تنزّل APK جديد.

## بياناتك

الحسابات والإعدادات محفوظة على الموبايل نفسه (localStorage و IndexedDB)، مش على أي سيرفر. مسح بيانات التطبيق من إعدادات الأندرويد بيمسح الحسابات، فخُد نسخة احتياطية من جوه التطبيق قبل أي حاجة زي كده.

## الربط مع التطبيق (JS bridge)

التطبيق بيعرّف للصفحة كائن اسمه `window.MyAccountsNative` (نسخة 1). لو موجود، الصفحة تقدر تطلب من الموبايل يحفظ أو يشارك بدل ما تعتمد على `navigator.share` أو تحميل من المتصفح.

```js
if (window.MyAccountsNative && window.MyAccountsNative.version) {
  MyAccountsNative.shareImage(dataUrl, "receipt.png");  // شيت المشاركة
  MyAccountsNative.saveImage(dataUrl, "receipt.png");   // الصور: Pictures/My Accounts
  MyAccountsNative.saveFile(dataUrl, "backup.json");    // التنزيلات: Downloads/My Accounts
}
```

- التلاتة بياخدوا data URL كامل بالـ mime prefix، وبيرجّعوا `true` لو الطلب اتقبل، و`false` لو الإدخال مرفوض (مش data URL، أو أكبر من حد الحجم، أو الصفحة مش صفحة التطبيق).
- النتيجة النهائية بترجع بعدين على الحدث `myaccounts-native-result`، والـ `detail` فيه `action` بقيمة `shareImage` أو `saveImage` أو `saveFile`، مع `ok` و`uri` و`error`:

```js
window.addEventListener("myaccounts-native-result", function (e) {
  // e.detail = { action: "saveImage", ok: true, uri: "content://..." }
});
```

ونفس الكائن بيتحط في `window.__myAccountsNativeResult`، ولو فيه `window.onMyAccountsNativeResult` هيتنادى برضه.

`ok: true` معناها إن العملية اتنفذت فعلًا: الصورة اتحفظت في المعرض، أو الملف اتحفظ في التنزيلات، أو شيت المشاركة اتفتح. المشاركة نفسها مفيش تأكيد إن حد اختار تطبيق، فأي حاجة بعد فتح الشيت مش معروفة للتطبيق.

الحفظ بيستخدم MediaStore على أندرويد 10+، وعلى 7–9 بيطلب صلاحية التخزين مرة واحدة. الصور المؤقتة للمشاركة بتتحفظ في كاش التطبيق وبتتنضف لوحدها.

## البناء

- `package`: `com.abdo.myaccounts`
- `minSdk 24` · `targetSdk 34` · `versionName 1.2`
- كل push على `main` بيبني APK على GitHub Actions، بيرفعها كـ artifact وبيحدّث release باسم `latest`.
- التوقيع: `KEYSTORE_B64` و`KEYSTORE_PASSWORD` في إعدادات الريبو. من غيرهم البناء بيشتغل بس بمفتاح مؤقت ومش هيعمل تحديث فوق تسطيب قديم.
- البناء محليًا: `gradle assembleDebug`
