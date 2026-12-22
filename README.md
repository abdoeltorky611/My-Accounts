# My Accounts

تطبيق أندرويد صغير بيلف نسخة الويب من تطبيق **My Accounts** جوه WebView.

## تحميل التطبيق

**[تحميل أحدث نسخة APK](https://github.com/abdoeltorky611/My-Accounts/releases/latest/download/app-debug.apk)**

## التركيب على الموبايل

1. افتح رابط التحميل من موبايلك.
2. لو المتصفح قال إن الملف ممكن يكون خطر، اختار «تحميل على أي حال» (Download anyway).
3. افتح الملف اللي اتحمّل.
4. لو ظهر «التثبيت من مصدر غير معروف»، اختار «الإعدادات» واسمح للمتصفح اللي فتح الملف إنه يثبّت تطبيقات، وبعدين ارجع واضغط «تثبيت».

التطبيق مش منشور على Google Play، فالتوقيع بتاعه توقيع تطوير (debug)، وده طبيعي للتسطيب المباشر.

## إزاي بيشتغل

التطبيق مش شايل نسخة من الويب جوّاه، هو بيفتح العنوان ده:

https://abdoeltorky611.github.io/my-accounts-preview/

يعني أي تحديث ينزل على GitHub Pages بيظهر في التطبيق المسطّب لوحده، من غير ما تنزّل APK جديد.

## بياناتك

الحسابات والإعدادات محفوظة على الموبايل نفسه (localStorage و IndexedDB)، مش على أي سيرفر. مسح بيانات التطبيق من إعدادات الأندرويد بيمسح الحسابات، فخُد نسخة احتياطية من جوه التطبيق قبل أي حاجة زي كده.

## الربط مع التطبيق (JS bridge)

التطبيق بيعرّف للصفحة كائن اسمه `window.MyAccountsNative` (نسخة 1). لو موجود، الصفحة تقدر تطلب من الموبايل يحفظ الصورة أو يشاركها بدل ما تعتمد على `navigator.share` أو تحميل من المتصفح.

```js
if (window.MyAccountsNative && window.MyAccountsNative.version) {
  MyAccountsNative.shareImage(dataUrl, "receipt.png"); // يفتح شيت المشاركة
  MyAccountsNative.saveImage(dataUrl, "receipt.png");  // يحفظ في الصور: Pictures/My Accounts
}
```

- الدالتين بيرجّعوا `true` لو الطلب اتقبل، و`false` لو الإدخال مرفوض (مش صورة، أو أكبر من حد الحجم، أو الصفحة مش صفحة التطبيق).
- النتيجة النهائية بترجع بشكل غير متزامن على الحدث `myaccounts-native-result`:

```js
window.addEventListener("myaccounts-native-result", function (e) {
  // e.detail = { action: "share" | "save", ok: true|false, uri?, error? }
});
```

ونفس الكائن بيتحط في `window.__myAccountsNativeResult`، ولو فيه `window.onMyAccountsNativeResult` هيتنادى برضه.

الحفظ بيستخدم MediaStore على أندرويد 10+، وعلى 7–9 بيطلب صلاحية التخزين مرة واحدة. الصور المؤقتة للمشاركة بتتحفظ في كاش التطبيق وبتتنضف لوحدها.

## البناء

- `package`: `com.abdo.myaccounts`
- `minSdk 24` · `targetSdk 34` · `versionName 1.1`
- كل push على `main` بيبني APK على GitHub Actions، بيرفعها كـ artifact وبيحدّث release باسم `latest`.
- البناء محليًا: `gradle assembleDebug`
