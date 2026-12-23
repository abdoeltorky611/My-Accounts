package com.abdo.myaccounts;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceResponse;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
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
    private static final int IMAGE_MAX_CHARS = 4000000;
    private static final int FILE_MAX_CHARS = 12000000;
    private static final long CACHE_MAX_AGE_MS = 60L * 60L * 1000L;
    private static final int SPLASH_MAX_MS = 8000;
    private static final String DOC_PATH = "/my-accounts-preview/";
    private static final String DOC_PATH_INDEX = "/my-accounts-preview/index.html";
    private static final String ASSET_NAME = "index.html";
    private static final String ASSET_HASH = "index.sha256";
    private static final String WEB_DIR = "web";
    private static final String STORED_NAME = "index.html";
    private static final String STORED_HASH = "index.sha256";
    private static final long UPDATE_DELAY_MS = 3000L;
    private static final int MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024;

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

    private FrameLayout root;
    private View splash;
    private Bundle restorePendingState;
    private WebView webView;
    private ValueCallback<Uri[]> pendingFileCallback;
    private ExecutorService io;
    private byte[] pendingSaveBytes;
    private String pendingSaveName;
    private String pendingSaveMime;
    private String pendingSaveMode;
    private String pendingSaveDataUrl;
    private String pendingSaveFilename;
    private volatile String lastKnownUrl;
    private final Object docLock = new Object();
    private boolean docResolved;
    private boolean servingAsset = true;
    private File activeFile;
    private String activeHash = "";
    private volatile boolean updateChecked;
    private ExecutorService bg;

    private static final class Decoded {
        byte[] bytes;
        String name;
        String mime;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        io = Executors.newSingleThreadExecutor();
        installCrashReporter();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor(BG));
        setContentView(root);

        buildSplash(root);

        if (savedInstanceState != null) {
            restorePendingState = savedInstanceState;
        }

        // The splash is on screen already. Creating a WebView is the slowest part of a cold
        // start, so let the first frame paint before paying for it.
        root.post(new Runnable() {
            @Override
            public void run() {
                createWebView();
            }
        });
    }

    /** Builds the WebView once the splash is visible, so it cannot delay the first frame. */
    private void createWebView() {
        try {
            if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) {
                return;
            }
            webView = new WebView(this);
            root.addView(webView, 0, new FrameLayout.LayoutParams(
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
            // LOAD_DEFAULT honours the server's cache headers, so a warm start reads the document
        // from the app's private disk cache and only revalidates when it is stale. Nothing here
        // ever calls clearCache or forces a network round trip.
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
            String userAgent = settings.getUserAgentString();
            if (userAgent != null) {
                settings.setUserAgentString(userAgent + " MyAccountsAndroid/1.6");
            }

            CookieManager.getInstance().setAcceptCookie(true);

            webView.setBackgroundColor(Color.parseColor(BG));
            webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

            webView.addJavascriptInterface(new NativeBridge(), BRIDGE_NAME);

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageStarted(WebView view, String url, Bitmap favicon) {
                    lastKnownUrl = url;
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    lastKnownUrl = url;
                    dismissSplash();
                }

                @Override
                public void onPageCommitVisible(WebView view, String url) {
                    lastKnownUrl = url;
                    dismissSplash();
                    scheduleUpdateCheck();
                }

                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    try {
                        if (request == null) {
                            return null;
                        }
                        Uri uri = request.getUrl();
                        if (isDocumentRequest(uri)) {
                            synchronized (docLock) {
                                resolveActiveDocument();
                            }
                            InputStream stream = openActiveDocument();
                            if (stream == null) {
                                return null;
                            }
                            Map<String, String> headers = new HashMap<String, String>();
                            headers.put("Cache-Control", "no-store");
                            return new WebResourceResponse("text/html", "utf-8", 200, "OK", headers, stream);
                        }
                        if (!isSameOrigin(uri)) {
                            return null;
                        }
                        String assetName = assetNameForPath(uri.getPath());
                        if (assetName == null) {
                            return null;
                        }
                        InputStream asset = getAssets().open(assetName);
                        Map<String, String> assetHeaders = new HashMap<String, String>();
                        assetHeaders.put("Cache-Control", "no-store");
                        return new WebResourceResponse(mimeForName(assetName), null, 200, "OK",
                                assetHeaders, asset);
                    } catch (Throwable t) {
                        return null;
                    }
                }

                @Override
                public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                    lastKnownUrl = url;
                }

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
                    dismissSplash();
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
                    } catch (Throwable notFound) {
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
                        dispatch(lower.startsWith("data:image/") ? "saveImage" : "saveFile", url, "download");
                        return;
                    }
                    if (lower.startsWith("blob:")) {
                        String js = "(function(){try{fetch(" + JSONObject.quote(url) + ")"
                                + ".then(function(r){return r.blob();})"
                                + ".then(function(b){var fr=new FileReader();fr.onload=function(){"
                                + "var d=fr.result;var n='download';"
                                + "try{if(String(b.type).indexOf('image/')===0){" + BRIDGE_NAME + ".saveImage(d,n);}"
                                + "else{" + BRIDGE_NAME + ".saveFile(d,n);}}catch(e){}};fr.readAsDataURL(b);})"
                                + ".catch(function(e){try{" + BRIDGE_NAME + ".reportProblem('saveFile','blob fetch failed: '+String(e));}catch(x){}});}catch(e){}})();";
                        webView.evaluateJavascript(js, null);
                        return;
                    }
                    openExternally(Uri.parse(url));
                }
            });

            if (restorePendingState != null) {
                webView.restoreState(restorePendingState);
                restorePendingState = null;
            }
            if (webView.getUrl() == null) {
                webView.loadUrl(HOME_URL);
            }
            root.postDelayed(splashTimeout, SPLASH_MAX_MS);
        } catch (Throwable t) {
            dismissSplash();
        }
    }

    private void buildSplash(FrameLayout container) {
        try {
            FrameLayout overlay = new FrameLayout(this);
            overlay.setBackgroundColor(Color.parseColor(BG));
            float density = getResources().getDisplayMetrics().density;
            int iconSize = (int) (88 * density);
            ImageView icon = new ImageView(this);
            icon.setImageResource(R.mipmap.ic_launcher);
            FrameLayout.LayoutParams iconParams =
                    new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
            overlay.addView(icon, iconParams);
            int spinnerSize = (int) (26 * density);
            ProgressBar spinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
            FrameLayout.LayoutParams spinnerParams =
                    new FrameLayout.LayoutParams(spinnerSize, spinnerSize, Gravity.CENTER);
            spinnerParams.topMargin = iconSize + (int) (20 * density);
            overlay.addView(spinner, spinnerParams);
            container.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            splash = overlay;
        } catch (Throwable t) {
            splash = null;
        }
    }

    private final Runnable splashTimeout = new Runnable() {
        @Override
        public void run() {
            dismissSplash();
        }
    };

    private void dismissSplash() {
        final View view = splash;
        if (view == null) {
            return;
        }
        splash = null;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    view.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                view.setVisibility(View.GONE);
                            } catch (Throwable ignored) {
                            }
                        }
                    }).start();
                } catch (Throwable t) {
                    try {
                        view.setVisibility(View.GONE);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    /** The object JavaScript sees as window.MyAccountsNative. No method may throw. */
    public class NativeBridge {

        @JavascriptInterface
        public String version() {
            return "1";
        }

        @JavascriptInterface
        public String deviceInfo() {
            try {
                JSONObject o = new JSONObject();
                o.put("sdkInt", Build.VERSION.SDK_INT);
                o.put("release", Build.VERSION.RELEASE);
                o.put("manufacturer", Build.MANUFACTURER == null ? "" : Build.MANUFACTURER);
                o.put("model", Build.MODEL == null ? "" : Build.MODEL);
                o.put("brand", Build.BRAND == null ? "" : Build.BRAND);
                o.put("package", getPackageName());
                return o.toString();
            } catch (Throwable t) {
                return "{\"sdkInt\":" + Build.VERSION.SDK_INT + ",\"error\":"
                        + JSONObject.quote(describe(t)) + "}";
            }
        }

        @JavascriptInterface
        public boolean copyText(String text) {
            try {
                if (text == null) {
                    notifyResult("copyText", false, null, "copy: empty text", null, null);
                    return false;
                }
                final String value = text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            ClipboardManager manager =
                                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (manager == null) {
                                notifyResult("copyText", false, null, "copy: clipboard service unavailable", null, null);
                                return;
                            }
                            manager.setPrimaryClip(ClipData.newPlainText("My Accounts", value));
                            String got = null;
                            ClipData current = manager.getPrimaryClip();
                            if (current != null && current.getItemCount() > 0
                                    && current.getItemAt(0).getText() != null) {
                                got = current.getItemAt(0).getText().toString();
                            }
                            if (got != null && got.equals(value)) {
                                notifyResult("copyText", true, null, null, "clipboard", null, null, value.length());
                            } else {
                                notifyResult("copyText", false, null,
                                        "copy: clipboard holds " + (got == null ? "nothing" : got.length() + " characters")
                                                + ", expected " + value.length(),
                                        null, null);
                            }
                        } catch (Throwable t) {
                            notifyResult("copyText", false, null, "copy: " + describe(t), null, null);
                        }
                    }
                });
                return true;
            } catch (Throwable t) {
                notifyResult("copyText", false, null, "copy: " + describe(t), null, null);
                return false;
            }
        }

        @JavascriptInterface
        public boolean reportProblem(String action, String message) {
            try {
                notifyResult(action == null ? "saveFile" : action, false, null,
                        message == null ? "reported by the page" : message, null, null);
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean shareImage(String dataUrl, String filename) {
            try {
                return dispatch("shareImage", dataUrl, filename);
            } catch (Throwable t) {
                reportThrown("shareImage", t);
                return false;
            }
        }

        @JavascriptInterface
        public boolean saveImage(String dataUrl, String filename) {
            try {
                return dispatch("saveImage", dataUrl, filename);
            } catch (Throwable t) {
                reportThrown("saveImage", t);
                return false;
            }
        }

        @JavascriptInterface
        public boolean saveFile(String dataUrl, String filename) {
            try {
                return dispatch("saveFile", dataUrl, filename);
            } catch (Throwable t) {
                reportThrown("saveFile", t);
                return false;
            }
        }
    }

    private void installCrashReporter() {
        try {
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread thread, Throwable error) {
                    try {
                        notifyResult("uncaught", false, null, describe(error), null, null);
                    } catch (Throwable ignored) {
                    }
                    if (previous != null) {
                        previous.uncaughtException(thread, error);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void reportThrown(String action, Throwable t) {
        notifyResult(action, false, null, "thrown: " + describe(t), null, null);
    }

    private boolean dispatch(String mode, String dataUrl, String filename) {
        if (!isTrustedPage()) {
            notifyResult(mode, false, null, "untrusted page: " + String.valueOf(lastKnownUrl), null, null);
            return false;
        }
        if (dataUrl == null || dataUrl.length() == 0) {
            notifyResult(mode, false, null, "empty payload", null, null);
            return false;
        }
        int limit = "saveFile".equals(mode) ? FILE_MAX_CHARS : IMAGE_MAX_CHARS;
        if (dataUrl.length() > limit) {
            notifyResult(mode, false, null,
                    "payload too large: " + dataUrl.length() + " characters (limit " + limit + ")", null, null);
            return false;
        }
        if (!dataUrl.startsWith("data:") || dataUrl.indexOf(',') < 0) {
            notifyResult(mode, false, null, "malformed data url: expected data:<mime>;base64,<payload>", null, null);
            return false;
        }
        if ("shareImage".equals(mode)) {
            io.execute(new Runnable() {
                @Override
                public void run() {
                    Decoded decoded = decodeOrReport("shareImage", dataUrl, filename);
                    if (decoded != null) {
                        shareNow(decoded);
                    }
                }
            });
            return true;
        }
        if ("saveFile".equals(mode)) {
            runSave("saveFile", dataUrl, filename);
            return true;
        }
        runSave("saveImage", dataUrl, filename);
        return true;
    }

    private void runSave(String mode, String dataUrl, String filename) {
        boolean needsPermission = Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED;
        if (needsPermission) {
            pendingSaveMode = mode;
            pendingSaveDataUrl = dataUrl;
            pendingSaveFilename = filename;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE_STORAGE);
                    } catch (Throwable t) {
                        notifyResult(pendingSaveMode, false, null,
                                "permission request failed: " + describe(t), null, null);
                        clearPending();
                    }
                }
            });
            return;
        }
        io.execute(new Runnable() {
            @Override
            public void run() {
                Decoded decoded = decodeOrReport(mode, dataUrl, filename);
                if (decoded == null) {
                    return;
                }
                if ("saveFile".equals(mode)) {
                    saveFileNow(decoded);
                } else {
                    saveImageNow(decoded);
                }
            }
        });
    }

    private Decoded decodeOrReport(String mode, String dataUrl, String filename) {
        Decoded decoded = null;
        try {
            decoded = decodeDataUrl(dataUrl, filename, "saveFile".equals(mode));
        } catch (Throwable t) {
            notifyResult(mode, false, null, "decode threw: " + describe(t), null, null);
            return null;
        }
        if (decoded == null) {
            notifyResult(mode, false, null, "decode failed: unsupported data url", null, null);
            return null;
        }
        if (decoded.bytes == null || decoded.bytes.length == 0) {
            notifyResult(mode, false, null, "decode produced 0 bytes from " + dataUrl.length() + " characters", null, null);
            return null;
        }
        return decoded;
    }

    private void saveImageNow(Decoded decoded) {
        if (Build.VERSION.SDK_INT >= 29) {
            String firstFailure = null;
            String[] paths = new String[]{
                    Environment.DIRECTORY_PICTURES + "/" + ALBUM,
                    Environment.DIRECTORY_PICTURES
            };
            for (String relativePath : paths) {
                String failure = tryMediaStore(decoded, "saveImage", false, relativePath);
                if (failure == null) {
                    return;
                }
                if (firstFailure == null) {
                    firstFailure = failure;
                }
            }
            cacheAndShare(decoded, "saveImage", firstFailure);
            return;
        }
        String failure = writeLegacy(decoded, "saveImage", Environment.DIRECTORY_PICTURES);
        if (failure != null) {
            cacheAndShare(decoded, "saveImage", failure);
        }
    }

    private void saveFileNow(Decoded decoded) {
        if (Build.VERSION.SDK_INT >= 29) {
            String firstFailure = null;
            String[] paths = new String[]{
                    Environment.DIRECTORY_DOWNLOADS + "/" + ALBUM,
                    Environment.DIRECTORY_DOWNLOADS
            };
            for (String relativePath : paths) {
                String failure = tryMediaStore(decoded, "saveFile", true, relativePath);
                if (failure == null) {
                    return;
                }
                if (firstFailure == null) {
                    firstFailure = failure;
                }
            }
            cacheAndShare(decoded, "saveFile", firstFailure);
            return;
        }
        String failure = writeLegacy(decoded, "saveFile", Environment.DIRECTORY_DOWNLOADS);
        if (failure != null) {
            cacheAndShare(decoded, "saveFile", failure);
        }
    }

    /** Writes one MediaStore row, reads it back, and reports. Null means written and verified. */
    private String tryMediaStore(Decoded decoded, String mode, boolean isFile, String relativePath) {
        Uri[] collections = isFile
                ? new Uri[]{MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI}
                : new Uri[]{MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI};
        ContentResolver resolver = getContentResolver();
        Uri uri = null;
        Uri collection = collections[0];
        StringBuilder insertNote = new StringBuilder();
        for (Uri candidate : collections) {
            collection = candidate;
            try {
                ContentValues values = new ContentValues();
                if (isFile) {
                    values.put(MediaStore.Downloads.DISPLAY_NAME, decoded.name);
                    values.put(MediaStore.Downloads.MIME_TYPE, decoded.mime);
                    values.put(MediaStore.Downloads.RELATIVE_PATH, relativePath);
                    values.put(MediaStore.Downloads.IS_PENDING, 1);
                } else {
                    values.put(MediaStore.Images.Media.DISPLAY_NAME, decoded.name);
                    values.put(MediaStore.Images.Media.MIME_TYPE, decoded.mime);
                    values.put(MediaStore.Images.Media.RELATIVE_PATH, relativePath);
                    values.put(MediaStore.Images.Media.IS_PENDING, 1);
                }
                uri = resolver.insert(candidate, values);
                if (uri != null) {
                    break;
                }
                insertNote.append("insert returned null uri on ").append(candidate).append("; ");
            } catch (Throwable t) {
                insertNote.append("insert threw on ").append(candidate).append(": ").append(describe(t)).append("; ");
                uri = null;
            }
        }
        if (uri == null) {
            return "insert: " + insertNote + "rel=" + relativePath + ", mime=" + decoded.mime
                    + ", name=" + decoded.name + ", bytes=" + decoded.bytes.length;
        }
        try {
            OutputStream os = resolver.openOutputStream(uri);
            if (os == null) {
                return "write: openOutputStream returned null (uri=" + uri + ")";
            }
            try {
                os.write(decoded.bytes);
                os.flush();
            } finally {
                try {
                    os.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            try {
                resolver.delete(uri, null, null);
            } catch (Throwable ignored) {
            }
            return "write: " + describe(t) + " (uri=" + uri + ")";
        }
        try {
            ContentValues done = new ContentValues();
            if (isFile) {
                done.put(MediaStore.Downloads.IS_PENDING, 0);
            } else {
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
            }
            int rows = resolver.update(uri, done, null, null);
            if (rows < 1) {
                return "finalize: IS_PENDING update affected " + rows + " rows (uri=" + uri + ")";
            }
        } catch (Throwable t) {
            return "finalize: " + describe(t) + " (uri=" + uri + ")";
        }
        String verifyFailure = verifyRow(uri, decoded);
        if (verifyFailure != null) {
            return "verify: " + verifyFailure + " (uri=" + uri + ", rel=" + relativePath + ")";
        }
        String visibilityFailure = verifyVisibleBy(collection, decoded);
        if (visibilityFailure != null) {
            return "visible: " + visibilityFailure + " (uri=" + uri + ", rel=" + relativePath + ")";
        }
        notifyResult(mode, true, uri.toString(), null, "mediastore", null,
                relativePath + "/" + decoded.name, decoded.bytes.length);
        return null;
    }

    private String verifyRow(Uri uri, Decoded decoded) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{MediaStore.MediaColumns.DISPLAY_NAME,
                                 MediaStore.MediaColumns.SIZE,
                                 MediaStore.MediaColumns.IS_PENDING},
                    null, null, null);
            if (cursor == null) {
                return "query returned null cursor";
            }
            if (!cursor.moveToFirst()) {
                return "row missing after write";
            }
            String name = cursor.getString(0);
            long size = cursor.getLong(1);
            int pending = cursor.getInt(2);
            if (size != decoded.bytes.length) {
                return "size mismatch (row=" + size + ", expected=" + decoded.bytes.length
                        + ", name=" + name + ")";
            }
            if (pending != 0) {
                return "row still pending";
            }
            return null;
        } catch (Throwable t) {
            return "query failed: " + describe(t);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Looks the row up by display name inside the collection, the way another app would. */
    private String verifyVisibleBy(Uri collection, Decoded decoded) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(collection,
                    new String[]{MediaStore.MediaColumns.DISPLAY_NAME,
                                 MediaStore.MediaColumns.SIZE,
                                 MediaStore.MediaColumns.RELATIVE_PATH},
                    MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                    new String[]{decoded.name}, null);
            if (cursor == null) {
                return "name query returned null cursor (name=" + decoded.name + ")";
            }
            if (!cursor.moveToFirst()) {
                return "no row found for name=" + decoded.name;
            }
            long size = cursor.getLong(1);
            String relative = cursor.getString(2);
            if (size <= 0) {
                return "row found but size=" + size + " (name=" + decoded.name + ", rel=" + relative + ")";
            }
            return null;
        } catch (Throwable t) {
            return "name query failed: " + describe(t);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private String writeLegacy(Decoded decoded, String mode, String directory) {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(directory), ALBUM);
            if (!dir.exists() && !dir.mkdirs()) {
                return "legacy: mkdir failed: " + dir.getAbsolutePath();
            }
            File out = new File(dir, decoded.name);
            FileOutputStream fos = new FileOutputStream(out);
            try {
                fos.write(decoded.bytes);
                fos.flush();
            } finally {
                try {
                    fos.close();
                } catch (Throwable ignored) {
                }
            }
            if (!out.exists() || out.length() != decoded.bytes.length) {
                return "legacy: verify failed (exists=" + out.exists() + ", length=" + out.length()
                        + ", expected=" + decoded.bytes.length + ")";
            }
            MediaScannerConnection.scanFile(this, new String[]{out.getAbsolutePath()},
                    new String[]{decoded.mime}, null);
            notifyResult(mode, true, Uri.fromFile(out).toString(), null, "legacy", null,
                    directory + "/" + ALBUM + "/" + decoded.name, decoded.bytes.length);
            return null;
        } catch (Throwable t) {
            return "legacy: " + describe(t);
        }
    }

    /** Last resort: keep the bytes in the app cache, expose them through FileProvider, open the share sheet. */
    private void cacheAndShare(Decoded decoded, String mode, String reason) {
        try {
            File file = writeToCache(decoded);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + PROVIDER_SUFFIX, file);
            boolean sheet = openChooser(uri, decoded.mime, decoded.name);
            notifyResult(mode, true, uri.toString(), null, "cache-share",
                    (reason == null ? "storage unavailable" : reason)
                            + (sheet ? "; share sheet opened" : "; share sheet unavailable"),
                    "cache/shared/" + decoded.name, decoded.bytes.length);
        } catch (Throwable t) {
            notifyResult(mode, false, null, "cache: " + describe(t), null, reason);
        }
    }

    private File writeToCache(Decoded decoded) throws Exception {
        File dir = new File(getCacheDir(), "shared");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new Exception("cache dir unavailable: " + dir.getAbsolutePath());
        }
        purgeOld(dir);
        File out = new File(dir, decoded.name);
        FileOutputStream fos = new FileOutputStream(out);
        try {
            fos.write(decoded.bytes);
            fos.flush();
        } finally {
            fos.close();
        }
        return out;
    }

    private boolean openChooser(Uri uri, String mime, String name) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_TITLE, name);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            final Intent chooser = Intent.createChooser(send, "\u0645\u0634\u0627\u0631\u0643\u0629 \u0627\u0644\u0645\u0644\u0641");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(chooser);
                    } catch (Throwable ignored) {
                    }
                }
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void shareNow(Decoded decoded) {
        try {
            File file = writeToCache(decoded);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + PROVIDER_SUFFIX, file);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(decoded.mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_TITLE, decoded.name);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            final Intent chooser = Intent.createChooser(send, "\u0645\u0634\u0627\u0631\u0643\u0629 \u0627\u0644\u0635\u0648\u0631\u0629");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(chooser);
                        notifyResult("shareImage", true, null, null, "chooser", null);
                    } catch (Throwable t) {
                        notifyResult("shareImage", false, null, "share: " + describe(t), null, null);
                    }
                }
            });
        } catch (Throwable t) {
            notifyResult("shareImage", false, null, "share: " + describe(t), null, null);
        }
    }

    /**
     * Serves the app document from inside the APK or from the stored copy. The request URL is
     * untouched, so the page keeps the exact origin https://abdoeltorky611.github.io and its
     * localStorage and IndexedDB stay where they are.
     */
    private static boolean isSameOrigin(Uri uri) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        String host = uri.getHost();
        return host != null && host.equalsIgnoreCase(HOME_HOST);
    }

    /** Maps a path under the app directory to a bundled asset name, or null when it is not bundled. */
    private static String assetNameForPath(String path) {
        if (path == null || !path.startsWith(DOC_PATH)) {
            return null;
        }
        String rest = path.substring(DOC_PATH.length());
        if (rest.length() == 0 || rest.equals(ASSET_NAME)) {
            return ASSET_NAME;
        }
        if (rest.indexOf('/') >= 0 || rest.length() > 64) {
            return null;
        }
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_')) {
                return null;
            }
        }
        return rest;
    }

    private static String mimeForName(String name) {
        String lower = name.toLowerCase(Locale.US);
        if (lower.endsWith(".html")) {
            return "text/html";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webmanifest") || lower.endsWith(".json")) {
            return "application/manifest+json";
        }
        if (lower.endsWith(".css")) {
            return "text/css";
        }
        if (lower.endsWith(".js")) {
            return "application/javascript";
        }
        return "application/octet-stream";
    }

    private static boolean isDocumentRequest(Uri uri) {
        if (uri == null) {
            return false;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        String host = uri.getHost();
        if (host == null || !host.equalsIgnoreCase(HOME_HOST)) {
            return false;
        }
        String path = uri.getPath();
        if (path == null) {
            return false;
        }
        return path.equals(DOC_PATH) || path.equals(DOC_PATH_INDEX);
    }

    private void resolveActiveDocument() {
        if (docResolved) {
            return;
        }
        docResolved = true;
        try {
            File dir = new File(getFilesDir(), WEB_DIR);
            File stored = new File(dir, STORED_NAME);
            File storedHash = new File(dir, STORED_HASH);
            if (stored.isFile() && stored.length() > 1000 && storedHash.isFile()) {
                String expected = readText(storedHash);
                String actual = sha256(stored);
                if (expected != null && actual != null && !actual.isEmpty()
                        && expected.trim().equalsIgnoreCase(actual)) {
                    activeFile = stored;
                    activeHash = actual;
                    servingAsset = false;
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
        activeFile = null;
        servingAsset = true;
        activeHash = bundledHash();
    }

    private InputStream openActiveDocument() {
        try {
            if (!servingAsset && activeFile != null && activeFile.isFile()) {
                return new FileInputStream(activeFile);
            }
            return getAssets().open(ASSET_NAME);
        } catch (Throwable t) {
            return null;
        }
    }

    private String bundledHash() {
        try {
            InputStream in = getAssets().open(ASSET_HASH);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[512];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                String text = out.toString("UTF-8").trim();
                if (!text.isEmpty()) {
                    return text;
                }
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private void scheduleUpdateCheck() {
        if (updateChecked) {
            return;
        }
        updateChecked = true;
        try {
            root.postDelayed(updateCheckRunnable, UPDATE_DELAY_MS);
        } catch (Throwable ignored) {
        }
    }

    private final Runnable updateCheckRunnable = new Runnable() {
        @Override
        public void run() {
            try {
                if (bg == null) {
                    return;
                }
                bg.execute(new Runnable() {
                    @Override
                    public void run() {
                        checkForNewerDocument();
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    };

    /** Downloads the live document and stores it for the next cold start. Never swaps this session. */
    private void checkForNewerDocument() {
        try {
            byte[] live = fetchUrl(HOME_URL);
            if (live == null || !looksLikeHtml(live)) {
                return;
            }
            String liveHash = sha256(live);
            if (liveHash == null || liveHash.isEmpty()) {
                return;
            }
            String current;
            synchronized (docLock) {
                resolveActiveDocument();
                current = activeHash;
            }
            if (current != null && current.equalsIgnoreCase(liveHash)) {
                return;
            }
            File dir = new File(getFilesDir(), WEB_DIR);
            if (!dir.exists() && !dir.mkdirs()) {
                return;
            }
            File temp = new File(dir, STORED_NAME + ".tmp");
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(live);
                out.flush();
            } finally {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            String tempHash = sha256(temp);
            if (tempHash == null || !tempHash.equalsIgnoreCase(liveHash)) {
                temp.delete();
                return;
            }
            File target = new File(dir, STORED_NAME);
            if (!temp.renameTo(target)) {
                temp.delete();
                return;
            }
            FileOutputStream hashOut = new FileOutputStream(new File(dir, STORED_HASH));
            try {
                hashOut.write(liveHash.getBytes("UTF-8"));
                hashOut.flush();
            } finally {
                try {
                    hashOut.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean looksLikeHtml(byte[] data) {
        if (data == null || data.length < 1000) {
            return false;
        }
        try {
            String head = new String(data, 0, Math.min(512, data.length), "UTF-8").toLowerCase(Locale.US).trim();
            if (head.length() > 0 && head.charAt(0) == '\ufeff') {
                head = head.substring(1).trim();
            }
            return head.startsWith("<!doctype") || head.startsWith("<html") || head.indexOf("<html") >= 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static byte[] fetchUrl(String address) {
        HttpURLConnection connection = null;
        InputStream in = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(25000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Cache-Control", "no-cache");
            connection.setRequestProperty("User-Agent", "MyAccountsAndroid-UpdateCheck");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            String type = connection.getContentType();
            if (type != null && type.toLowerCase(Locale.US).indexOf("text/html") < 0) {
                return null;
            }
            in = connection.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_DOWNLOAD_BYTES) {
                    return null;
                }
            }
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readText(File file) {
        try {
            FileInputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[512];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                }
                return out.toString("UTF-8");
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static String toHex(byte[] data) {
        StringBuilder builder = new StringBuilder(data.length * 2);
        for (int i = 0; i < data.length; i++) {
            int value = data[i] & 0xFF;
            if (value < 16) {
                builder.append('0');
            }
            builder.append(Integer.toHexString(value));
        }
        return builder.toString();
    }

    private static String sha256(byte[] data) {
        try {
            return toHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Throwable t) {
            return "";
        }
    }

    private static String sha256(File file) {
        FileInputStream in = null;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            in = new FileInputStream(file);
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            return toHex(digest.digest());
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private boolean isTrustedPage() {
        String url = lastKnownUrl;
        if (url == null) {
            return false;
        }
        try {
            String host = Uri.parse(url).getHost();
            return host != null && (host.equalsIgnoreCase(HOME_HOST) || host.endsWith("." + HOME_HOST));
        } catch (Throwable t) {
            return false;
        }
    }

    private Decoded decodeDataUrl(String dataUrl, String filename, boolean keepMime) {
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
            try {
                bytes = Uri.decode(payload).getBytes("UTF-8");
            } catch (java.io.UnsupportedEncodingException e) {
                bytes = Uri.decode(payload).getBytes();
            }
        }
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        Decoded decoded = new Decoded();
        decoded.bytes = bytes;
        decoded.mime = mime;
        decoded.name = buildFileName(filename, mime);
        return decoded;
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

    private void purgeOld(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (File f : files) {
            if (now - f.lastModified() > CACHE_MAX_AGE_MS) {
                f.delete();
            }
        }
    }

    private static String describe(Throwable t) {
        if (t == null) {
            return "unknown";
        }
        String message = t.getMessage();
        String text = t.getClass().getName() + (message == null ? ": null" : ": " + message);
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }

    private void notifyResult(String action, boolean ok, String uri,
                              String error, String via, String warning) {
        notifyResult(action, ok, uri, error, via, warning, null, -1);
    }

    private void notifyResult(final String action, final boolean ok, final String uri,
                              final String error, final String via, final String warning,
                              final String path, final int size) {
        try {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (webView == null) {
                            return;
                        }
                        JSONObject detail = new JSONObject();
                        detail.put("action", action);
                        detail.put("ok", ok);
                        if (uri != null) {
                            detail.put("uri", uri);
                        }
                        if (error != null) {
                            detail.put("error", error);
                        }
                        if (via != null) {
                            detail.put("via", via);
                        }
                        if (warning != null) {
                            detail.put("warning", warning);
                        }
                        if (path != null) {
                            detail.put("path", path);
                        }
                        if (size >= 0) {
                            detail.put("size", size);
                        }
                        String js = "(function(){var d=" + detail.toString() + ";"
                                + "window.__myAccountsNativeResult=d;"
                                + "try{if(typeof window.onMyAccountsNativeResult==='function'){window.onMyAccountsNativeResult(d);}}catch(e){}"
                                + "try{window.dispatchEvent(new CustomEvent('myaccounts-native-result',{detail:d}));}catch(e){}})();";
                        webView.evaluateJavascript(js, null);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void clearPending() {
        pendingSaveBytes = null;
        pendingSaveName = null;
        pendingSaveMime = null;
        pendingSaveMode = null;
        pendingSaveDataUrl = null;
        pendingSaveFilename = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_WRITE_STORAGE) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            final String mode = pendingSaveMode;
            final String dataUrl = pendingSaveDataUrl;
            final String filename = pendingSaveFilename;
            if (granted && dataUrl != null) {
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        Decoded decoded = decodeOrReport(mode, dataUrl, filename);
                        if (decoded == null) {
                            return;
                        }
                        if ("saveFile".equals(mode)) {
                            saveFileNow(decoded);
                        } else {
                            saveImageNow(decoded);
                        }
                    }
                });
            } else if (!granted) {
                notifyResult(mode == null ? "saveImage" : mode, false, null,
                        "permission denied: WRITE_EXTERNAL_STORAGE", null, null);
            }
            clearPending();
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void showOffline(WebView view) {
        try {
            view.loadDataWithBaseURL(null, OFFLINE_HTML, "text/html", "utf-8", null);
        } catch (Throwable ignored) {
        }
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
        } catch (Throwable ignored) {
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
            try {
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
            } catch (Throwable ignored) {
            }
            try {
                pendingFileCallback.onReceiveValue(results);
            } catch (Throwable ignored) {
            }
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
        try {
            if (webView != null) {
                webView.saveState(outState);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        try {
            if (io != null) {
                io.shutdownNow();
            }
            if (bg != null) {
                bg.shutdownNow();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (webView != null) {
                webView.setWebChromeClient(null);
                webView.destroy();
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
