package com.abdo.myaccounts;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String HOME_URL = "https://abdoeltorky611.github.io/my-accounts-preview/";
    private static final String HOME_HOST = "abdoeltorky611.github.io";
    private static final String BG = "#F7F4FF";
    private static final String BRIDGE_NAME = "MyAccountsNative";
    private static final String PROVIDER_SUFFIX = ".fileprovider";
    private static final String ALBUM = "My Accounts";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_WRITE_STORAGE = 1002;
    private static final int MAX_DATA_URL_CHARS = 48 * 1024 * 1024;
    private static final long CACHE_MAX_AGE_MS = 60L * 60L * 1000L;

    private static final String OFFLINE_HTML =
            "<!doctype html><html lang=\"ar\" dir=\"rtl\"><head><meta charset=\"utf-8\">"
            + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
            + "<style>html,body{height:100%%;margin:0;background:" + BG + ";color:#1d1b25;"
            + "font-family:system-ui,-apple-system,'Segoe UI',Roboto,sans-serif}"
            + "body{display:flex;align-items:center;justify-content:center;padding:24px;text-align:center}"
            + "div{max-width:320px}p{font-size:15px;line-height:1.7;color:#4a4557}"
            + "a{display:inline-block;margin-top:18px;padding:12px 22px;border-radius:999px;"
            + "background:#132952;color:#fff;text-decoration:none;font-size:15px}</style></head><body><div>"
            + "<h2>\u0645\u0641\u064a\u0634 \u0627\u062a\u0635\u0627\u0644 \u0628\u0627\u0644\u0625\u0646\u062a\u0631\u0646\u062a</h2>"
            + "<p>\u0627\u0644\u062a\u0637\u0628\u064a\u0642 \u0645\u062d\u062a\u0627\u062c \u0646\u062a \u0639\u0634\u0627\u0646 \u064a\u0641\u062a\u062d \u062d\u0633\u0627\u0628\u0627\u062a\u0643. "
            + "\u0634\u064a\u0643 \u0639\u0644\u0649 \u0627\u0644\u0648\u0627\u064a \u0641\u0627\u064a \u0623\u0648 \u0627\u0644\u062f\u0627\u062a\u0627\u060c \u0648\u0628\u0639\u062f\u064a\u0646 \u062c\u0631\u0651\u0628 \u062a\u0627\u0646\u064a.</p>"
            + "<a href=\"" + HOME_URL + "\">\u0625\u0639\u0627\u062f\u0629 \u0627\u0644\u0645\u062d\u0627\u0648\u0644\u0629</a>"
            + "</div></body></html>";

    private WebView webView;
    private ValueCallback<Uri[]> pendingFileCallback;
    private ExecutorService io;
    private byte[] pendingSaveBytes;
    private String pendingSaveName;
    private String pendingSaveMime;
    private String pendingSaveMode;

    private static final class Decoded {
        byte[] bytes;
        String name;
        String mime;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        io = Executors.newSingleThreadExecutor();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor(BG));
        setContentView(root);

        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        String userAgent = settings.getUserAgentString();
        if (userAgent != null) {
            settings.setUserAgentString(userAgent + " MyAccountsAndroid/1.2");
        }

        CookieManager.getInstance().setAcceptCookie(true);

        webView.setBackgroundColor(Color.parseColor(BG));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        webView.addJavascriptInterface(new NativeBridge(), BRIDGE_NAME);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUri(request.getUrl());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUri(Uri.parse(url));
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    showOffline(view);
                }
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                String current = view.getUrl();
                if (failingUrl != null && failingUrl.equals(current)) {
                    showOffline(view);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (pendingFileCallback != null) {
                    pendingFileCallback.onReceiveValue(null);
                    pendingFileCallback = null;
                }
                pendingFileCallback = callback;
                try {
                    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(pickMimeType(params));
                    if (params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(Intent.createChooser(intent, "\u0627\u062e\u062a\u064a\u0627\u0631 \u0645\u0644\u0641"),
                            REQ_FILE_CHOOSER);
                    return true;
                } catch (ActivityNotFoundException notFound) {
                    pendingFileCallback = null;
                    return false;
                }
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimetype, long contentLength) {
                if (url == null) {
                    return;
                }
                String lower = url.toLowerCase(Locale.US);
                if (lower.startsWith("data:")) {
                    handlePayload(lower.startsWith("data:image/") ? "saveImage" : "saveFile", url, "download");
                    return;
                }
                if (lower.startsWith("blob:")) {
                    String js = "(function(){try{fetch(" + JSONObject.quote(url) + ")"
                            + ".then(function(r){return r.blob();})"
                            + ".then(function(b){var fr=new FileReader();fr.onload=function(){"
                            + "var d=fr.result;var n='download';"
                            + "try{if(String(b.type).indexOf('image/')===0){" + BRIDGE_NAME + ".saveImage(d,n);}"
                            + "else{" + BRIDGE_NAME + ".saveFile(d,n);}}catch(e){}};fr.readAsDataURL(b);})"
                            + ".catch(function(){});}catch(e){}})();";
                    webView.evaluateJavascript(js, null);
                    return;
                }
                openExternally(Uri.parse(url));
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        }
        if (webView.getUrl() == null) {
            webView.loadUrl(HOME_URL);
        }
    }

    /** The object JavaScript sees as window.MyAccountsNative. */
    public class NativeBridge {

        @JavascriptInterface
        public String version() {
            return "1";
        }

        @JavascriptInterface
        public boolean shareImage(String dataUrl, String filename) {
            return handlePayload("shareImage", dataUrl, filename);
        }

        @JavascriptInterface
        public boolean saveImage(String dataUrl, String filename) {
            return handlePayload("saveImage", dataUrl, filename);
        }

        @JavascriptInterface
        public boolean saveFile(String dataUrl, String filename) {
            return handlePayload("saveFile", dataUrl, filename);
        }
    }

    private boolean handlePayload(final String mode, final String dataUrl, final String filename) {
        if (!isTrustedPage()) {
            notifyResult(mode, false, null, "untrusted page");
            return false;
        }
        if (dataUrl == null || dataUrl.length() < 12) {
            notifyResult(mode, false, null, "empty payload");
            return false;
        }
        if (dataUrl.length() > MAX_DATA_URL_CHARS) {
            notifyResult(mode, false, null, "payload too large");
            return false;
        }
        final Decoded decoded = decodeDataUrl(dataUrl, filename, "saveFile".equals(mode));
        if (decoded == null) {
            notifyResult(mode, false, null, "unsupported data url");
            return false;
        }
        if ("shareImage".equals(mode)) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    doShare(decoded);
                }
            });
            return true;
        }
        if (Build.VERSION.SDK_INT >= 29
                || checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            io.execute(new Runnable() {
                @Override
                public void run() {
                    if ("saveFile".equals(mode)) {
                        doSaveFile(decoded);
                    } else {
                        doSave(decoded);
                    }
                }
            });
            return true;
        }
        pendingSaveBytes = decoded.bytes;
        pendingSaveName = decoded.name;
        pendingSaveMime = decoded.mime;
        pendingSaveMode = mode;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE_STORAGE);
            }
        });
        return true;
    }

    private boolean isTrustedPage() {
        String url = webView == null ? null : webView.getUrl();
        if (url == null) {
            return false;
        }
        try {
            String host = Uri.parse(url).getHost();
            return host != null && (host.equalsIgnoreCase(HOME_HOST) || host.endsWith("." + HOME_HOST));
        } catch (Exception e) {
            return false;
        }
    }

    private Decoded decodeDataUrl(String dataUrl, String filename, boolean keepMime) {
        try {
            int comma = dataUrl.indexOf(',');
            if (comma < 0) {
                return null;
            }
            String header = dataUrl.substring(0, comma);
            String payload = dataUrl.substring(comma + 1);
            String mime = keepMime ? "application/octet-stream" : "image/png";
            int colon = header.indexOf(':');
            int semi = header.indexOf(';');
            if (colon >= 0 && semi > colon) {
                String declared = header.substring(colon + 1, semi).trim();
                if (!declared.isEmpty()) {
                    mime = declared;
                }
            }
            if (!keepMime && !mime.toLowerCase(Locale.US).startsWith("image/")) {
                mime = "image/png";
            }
            byte[] bytes;
            if (header.toLowerCase(Locale.US).contains(";base64")) {
                bytes = Base64.decode(payload, Base64.DEFAULT);
            } else {
                bytes = Uri.decode(payload).getBytes("UTF-8");
            }
            if (bytes == null || bytes.length == 0) {
                return null;
            }
            Decoded decoded = new Decoded();
            decoded.bytes = bytes;
            decoded.mime = mime;
            decoded.name = buildFileName(filename, mime);
            return decoded;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String extensionFor(String mime) {
        String m = mime.toLowerCase(Locale.US);
        if (m.contains("jpeg") || m.contains("jpg")) {
            return ".jpg";
        }
        if (m.contains("webp")) {
            return ".webp";
        }
        if (m.contains("gif")) {
            return ".gif";
        }
        if (m.contains("heic")) {
            return ".heic";
        }
        if (m.contains("png")) {
            return ".png";
        }
        if (m.contains("pdf")) {
            return ".pdf";
        }
        if (m.contains("json")) {
            return ".json";
        }
        if (m.contains("csv")) {
            return ".csv";
        }
        if (m.contains("zip")) {
            return ".zip";
        }
        if (m.contains("text") || m.contains("plain")) {
            return ".txt";
        }
        return ".bin";
    }

    private static String buildFileName(String filename, String mime) {
        String base = filename == null ? "" : filename.trim();
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < base.length() && safe.length() < 60; i++) {
            char c = base.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-') {
                safe.append(c);
            } else if (c == ' ') {
                safe.append('-');
            }
        }
        String name = safe.toString();
        int dot = name.lastIndexOf('.');
        if (dot <= 0) {
            name = (name.isEmpty() ? "my-accounts" : name) + extensionFor(mime);
        }
        return name;
    }

    private void doShare(Decoded decoded) {
        try {
            File dir = new File(getCacheDir(), "shared");
            if (!dir.exists() && !dir.mkdirs()) {
                notifyResult("shareImage", false, null, "cache unavailable");
                return;
            }
            purgeOld(dir);
            File out = new File(dir, decoded.name);
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(decoded.bytes);
            fos.flush();
            fos.close();
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + PROVIDER_SUFFIX, out);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(decoded.mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_TITLE, decoded.name);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, "\u0645\u0634\u0627\u0631\u0643\u0629 \u0627\u0644\u0635\u0648\u0631\u0629");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(chooser);
            notifyResult("shareImage", true, uri.toString(), null);
        } catch (Throwable t) {
            notifyResult("shareImage", false, null, t.getClass().getSimpleName());
            toast("\u0645\u0634 \u0642\u0627\u062f\u0631 \u0623\u0634\u0627\u0631\u0643 \u0627\u0644\u0635\u0648\u0631\u0629");
        }
    }

    private void doSave(Decoded decoded) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver resolver = getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, decoded.name);
                values.put(MediaStore.Images.Media.MIME_TYPE, decoded.mime);
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + ALBUM);
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    notifyResult("saveImage", false, null, "insert failed");
                    return;
                }
                OutputStream os = resolver.openOutputStream(uri);
                if (os == null) {
                    resolver.delete(uri, null, null);
                    notifyResult("saveImage", false, null, "open failed");
                    return;
                }
                os.write(decoded.bytes);
                os.flush();
                os.close();
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                resolver.update(uri, done, null, null);
                notifyResult("saveImage", true, uri.toString(), null);
                return;
            }
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM);
            if (!dir.exists() && !dir.mkdirs()) {
                notifyResult("saveImage", false, null, "folder unavailable");
                toast("\u0645\u0634 \u0642\u0627\u062f\u0631 \u0623\u062d\u0641\u0638 \u0627\u0644\u0635\u0648\u0631\u0629");
                return;
            }
            File out = new File(dir, decoded.name);
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(decoded.bytes);
            fos.flush();
            fos.close();
            MediaScannerConnection.scanFile(this, new String[]{out.getAbsolutePath()},
                    new String[]{decoded.mime}, null);
            notifyResult("saveImage", true, Uri.fromFile(out).toString(), null);
        } catch (Throwable t) {
            notifyResult("saveImage", false, null, t.getClass().getSimpleName());
            toast("\u0645\u0634 \u0642\u0627\u062f\u0631 \u0623\u062d\u0641\u0638 \u0627\u0644\u0635\u0648\u0631\u0629");
        }
    }

    private void doSaveFile(Decoded decoded) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver resolver = getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, decoded.name);
                values.put(MediaStore.Downloads.MIME_TYPE, decoded.mime);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + ALBUM);
                values.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    notifyResult("saveFile", false, null, "insert failed");
                    return;
                }
                OutputStream os = resolver.openOutputStream(uri);
                if (os == null) {
                    resolver.delete(uri, null, null);
                    notifyResult("saveFile", false, null, "open failed");
                    return;
                }
                os.write(decoded.bytes);
                os.flush();
                os.close();
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                resolver.update(uri, done, null, null);
                notifyResult("saveFile", true, uri.toString(), null);
                return;
            }
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), ALBUM);
            if (!dir.exists() && !dir.mkdirs()) {
                notifyResult("saveFile", false, null, "folder unavailable");
                return;
            }
            File out = new File(dir, decoded.name);
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(decoded.bytes);
            fos.flush();
            fos.close();
            MediaScannerConnection.scanFile(this, new String[]{out.getAbsolutePath()},
                    new String[]{decoded.mime}, null);
            notifyResult("saveFile", true, Uri.fromFile(out).toString(), null);
        } catch (Throwable t) {
            notifyResult("saveFile", false, null, t.getClass().getSimpleName());
            toast("\u0645\u0634 \u0642\u0627\u062f\u0631 \u0623\u062d\u0641\u0638 \u0627\u0644\u0645\u0644\u0641");
        }
    }

    private void purgeOld(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (File f : files) {
            if (now - f.lastModified() > CACHE_MAX_AGE_MS) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private void toast(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void notifyResult(final String action, final boolean ok, final String uri, final String error) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView == null) {
                    return;
                }
                JSONObject detail = new JSONObject();
                try {
                    detail.put("action", action);
                    detail.put("ok", ok);
                    if (uri != null) {
                        detail.put("uri", uri);
                    }
                    if (error != null) {
                        detail.put("error", error);
                    }
                } catch (Throwable ignored) {
                }
                String js = "(function(){var d=" + detail.toString() + ";"
                        + "window.__myAccountsNativeResult=d;"
                        + "try{if(typeof window.onMyAccountsNativeResult==='function'){window.onMyAccountsNativeResult(d);}}catch(e){}"
                        + "try{window.dispatchEvent(new CustomEvent('myaccounts-native-result',{detail:d}));}catch(e){}})();";
                try {
                    webView.evaluateJavascript(js, null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_WRITE_STORAGE) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            final String mode = pendingSaveMode;
            if (granted && pendingSaveBytes != null) {
                final Decoded decoded = new Decoded();
                decoded.bytes = pendingSaveBytes;
                decoded.name = pendingSaveName;
                decoded.mime = pendingSaveMime;
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        if ("saveFile".equals(mode)) {
                            doSaveFile(decoded);
                        } else {
                            doSave(decoded);
                        }
                    }
                });
            } else if (!granted) {
                notifyResult(mode == null ? "saveImage" : mode, false, null, "permission denied");
            }
            pendingSaveBytes = null;
            pendingSaveName = null;
            pendingSaveMime = null;
            pendingSaveMode = null;
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void showOffline(WebView view) {
        view.loadDataWithBaseURL(null, OFFLINE_HTML, "text/html", "utf-8", null);
    }

    private static String pickMimeType(WebChromeClient.FileChooserParams params) {
        String[] accept = params == null ? null : params.getAcceptTypes();
        if (accept != null) {
            for (String raw : accept) {
                if (raw == null) {
                    continue;
                }
                String type = raw.trim().toLowerCase(Locale.US);
                if (type.startsWith("image/")) {
                    return "image/*";
                }
                if (type.startsWith("video/")) {
                    return "video/*";
                }
                if (type.startsWith("audio/")) {
                    return "audio/*";
                }
                if ("application/pdf".equals(type)) {
                    return "application/pdf";
                }
            }
        }
        return "*/*";
    }

    private boolean handleUri(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return false;
        }
        scheme = scheme.toLowerCase(Locale.US);
        if ("http".equals(scheme) || "https".equals(scheme)) {
            String host = uri.getHost();
            if (host != null && (host.equalsIgnoreCase(HOME_HOST) || host.endsWith("." + HOME_HOST))) {
                return false;
            }
            openExternally(uri);
            return true;
        }
        if ("mailto".equals(scheme) || "tel".equals(scheme) || "sms".equals(scheme)
                || "whatsapp".equals(scheme) || "intent".equals(scheme) || "market".equals(scheme)) {
            openExternally(uri);
            return true;
        }
        return false;
    }

    private void openExternally(Uri uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
            // No app can open this link; stay in the app.
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE_CHOOSER) {
            if (pendingFileCallback == null) {
                super.onActivityResult(requestCode, resultCode, data);
                return;
            }
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        results[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            pendingFileCallback.onReceiveValue(results);
            pendingFileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    protected void onDestroy() {
        if (io != null) {
            io.shutdownNow();
        }
        if (webView != null) {
            webView.setWebChromeClient(null);
            webView.destroy();
        }
        super.onDestroy();
    }
}
