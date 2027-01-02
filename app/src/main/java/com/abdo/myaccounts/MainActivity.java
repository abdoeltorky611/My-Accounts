package com.abdo.myaccounts;

import java.io.InputStream;
import java.io.FileInputStream;
import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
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
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.FragmentActivity;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends FragmentActivity {

    private static final String HOME_URL = "https://abdoeltorky611.github.io/my-accounts-preview/";
    private static final String HOME_HOST = "abdoeltorky611.github.io";
    private static final String HOME_PATH = "/my-accounts-preview/";
    private static final String BG = "#FFFFFF";
    private static final String BRIDGE_NAME = "MyAccountsNative";
    private static final String BIO_NAME = "NativeBio";
    private static final String PROVIDER_SUFFIX = ".fileprovider";
    private static final String ALBUM = "My Accounts";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_WRITE_STORAGE = 1002;
    private static final int REQ_DRIVE = 1003, REQ_DRIVE_COPY = 1004;
    private static final int IMAGE_MAX_CHARS = 40000000;
    private static final int FILE_MAX_CHARS = 64000000;
    private static final long CACHE_MAX_AGE_MS = 60L * 60L * 1000L;
    private static final int SPLASH_MAX_MS = 3000;

    /** Shown only if the bundled page itself fails to load, which would mean a broken build. */
    private static final String ERROR_HTML =
            "<!doctype html><meta charset=\"utf-8\"><body dir=\"rtl\" style=\"font-family:sans-serif;padding:32px;text-align:center\">"
            + "\u0645\u0644\u0641\u0627\u062a \u0627\u0644\u062a\u0637\u0628\u064a\u0642 \u0645\u0634 \u0645\u0642\u0631\u0648\u0621\u0629. \u062b\u0628\u0651\u062a \u0627\u0644\u0646\u0633\u062e\u0629 \u062a\u0627\u0646\u064a \u0641\u0648\u0642 \u0627\u0644\u0645\u0648\u062c\u0648\u062f\u0629.</body>";

    private FrameLayout root;
    private View splash;
    private Bundle restorePendingState;
    private final Set<String> bioPending = Collections.synchronizedSet(new HashSet<String>());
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
        paintBars(Color.parseColor(BG));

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
            // Every file ships inside the APK, so there is nothing worth caching.
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            String userAgent = settings.getUserAgentString();
            if (userAgent != null) {
                settings.setUserAgentString(userAgent + " MyAccountsAndroid/1.8");
            }

            CookieManager.getInstance().setAcceptCookie(true);

            webView.setBackgroundColor(Color.parseColor(BG));
            webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

            webView.addJavascriptInterface(new NativeBridge(), BRIDGE_NAME);
            webView.addJavascriptInterface(new NativeBio(), BIO_NAME);
            webView.addJavascriptInterface(new NativeVault(), VAULT_NAME);
            webView.addJavascriptInterface(new NativeSecret(), "NativeSecret");
            webView.addJavascriptInterface(new NativeDrive(), "NativeDrive");

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    return serveBundled(request.getUrl());
                }

                @Override
                public void onPageStarted(WebView view, String url, Bitmap favicon) {
                    lastKnownUrl = url;
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    lastKnownUrl = url;
                    dismissSplashWhenDrawn(view);
                }

                @Override
                public void onPageCommitVisible(WebView view, String url) {
                    lastKnownUrl = url;
                    // the first screen is often ready before every resource has finished loading
                    dismissSplashWhenDrawn(view);
                }

                @Override
                public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                    lastKnownUrl = url;
                }

                @Override
                public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    boolean crashed = Build.VERSION.SDK_INT >= 26 && detail != null && detail.didCrash();
                    recoverFromRendererGone(crashed);
                    // Returning true means "we handled it". Without this the whole app is killed
                    // when the page's renderer dies, which is what a huge restore file causes.
                    return true;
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
            // Watch for the first screen from the start instead of waiting for the page to
            // finish loading.
            dismissSplashWhenDrawn(webView);
        } catch (Throwable t) {
            dismissSplash();
        }
    }

    /**
     * Called when the page's renderer process is gone (out of memory or a crash). The WebView is
     * unusable at that point, so drop it, tell the user, and build a fresh one on the same page.
     * The page keeps its data in localStorage, so a reload is enough to get back to where he was.
     */
    private void recoverFromRendererGone(boolean crashed) {
        try {
            pendingFileCallback = null;
        } catch (Throwable ignored) {
        }
        try {
            if (webView != null) {
                root.removeView(webView);
                webView.setWebChromeClient(null);
                webView.setWebViewClient(null);
                webView.destroy();
            }
        } catch (Throwable ignored) {
        }
        webView = null;
        try {
            String text = crashed
                    ? "\u062d\u0635\u0644\u062a \u0645\u0634\u0643\u0644\u0629 \u0641\u064a \u0627\u0644\u0635\u0641\u062d\u0629\u060c \u0648\u0628\u0646\u0641\u062a\u062d\u0647\u0627 \u062a\u0627\u0646\u064a"
                    : "\u0627\u0644\u0630\u0627\u0643\u0631\u0629 \u0642\u0644\u062a\u060c \u0648\u0628\u0646\u0641\u062a\u062d \u0627\u0644\u0635\u0641\u062d\u0629 \u062a\u0627\u0646\u064a";
            Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
        try {
            root.post(new Runnable() {
                @Override
                public void run() {
                    createWebView();
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** One colour from top to bottom; dark icons on light colours, light icons on dark ones. */
    private void paintBars(int color) {
        try {
            android.view.Window window = getWindow();
            window.setStatusBarColor(color);
            window.setNavigationBarColor(color);
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                window.setStatusBarContrastEnforced(false);
                window.setNavigationBarContrastEnforced(false);
            }
            boolean light = (Color.red(color) * 299 + Color.green(color) * 587
                    + Color.blue(color) * 114) / 1000 > 150;
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility();
            int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                mask |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(light ? (flags | mask) : (flags & ~mask));
        } catch (Throwable ignored) {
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

    private void dismissSplashWhenDrawn(final WebView view) {
        if (splash == null || view == null) {
            return;
        }
        view.evaluateJavascript("!!document.querySelector('.ma-app')",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if ("true".equals(value)) {
                            dismissSplash();
                        } else if (splash != null) {
                            view.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    dismissSplashWhenDrawn(view);
                                }
                            }, 32);
                        }
                    }
                });
    }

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
                    view.animate().alpha(0f).setDuration(80).withEndAction(new Runnable() {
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
    /**
     * The object JavaScript sees as window.NativeBio. A WebView has no WebAuthn, so fingerprint
     * unlock happens here and is handed back through window.__nativeBioResult. Only the two
     * annotated methods below are reachable from the page.
     */
    public class NativeBio {

        @JavascriptInterface
        public String available() {
            try {
                BiometricManager manager = BiometricManager.from(MainActivity.this);
                int result = manager.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK);
                return result == BiometricManager.BIOMETRIC_SUCCESS ? "1" : "0";
            } catch (Throwable t) {
                return "0";
            }
        }

        @JavascriptInterface
        public void authenticate(String requestId) {
            final String id = requestId == null ? "" : requestId;
            try {
                if (!bioPending.add(id)) {
                    return;
                }
            } catch (Throwable t) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    showBiometricPrompt(id);
                }
            });
        }
    }

    private void showBiometricPrompt(final String requestId) {
        try {
            if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) {
                finishBio(requestId, false);
                return;
            }
            BiometricPrompt prompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            finishBio(requestId, true);
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            finishBio(requestId, false);
                        }

                        @Override
                        public void onAuthenticationFailed() {
                            // One finger did not match: the prompt stays up and the page keeps waiting.
                        }
                    });
            BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(appTitle())
                    .setNegativeButtonText(cancelLabel())
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .setConfirmationRequired(false)
                    .build();
            prompt.authenticate(info);
        } catch (Throwable t) {
            finishBio(requestId, false);
        }
    }

    private String appTitle() {
        try {
            CharSequence label = getPackageManager().getApplicationLabel(getApplicationInfo());
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        return "My Accounts";
    }

    private String cancelLabel() {
        try {
            return getString(android.R.string.cancel);
        } catch (Throwable t) {
            return "Cancel";
        }
    }

    /** Answers the page exactly once for each requestId, whatever the outcome. */
    private void finishBio(final String requestId, final boolean ok) {
        if (requestId == null) {
            return;
        }
        boolean first;
        try {
            first = bioPending.remove(requestId);
        } catch (Throwable t) {
            first = false;
        }
        if (!first) {
            return;
        }
        final String script = "window.__nativeBioResult(" + JSONObject.quote(requestId) + ", "
                + (ok ? "true" : "false") + ")";
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (webView != null) {
                        webView.evaluateJavascript(script, null);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    // ---- NativeVault: the page's AES key, wrapped by a Keystore key that needs a fingerprint ----

    private static final String VAULT_NAME = "NativeVault";
    private static final String VAULT_KEY_ALIAS = "myaccounts.vault.kek";
    private static final String VAULT_PREFS = "myaccounts_vault";
    private static final String VAULT_BLOB = "wrapped";
    private final Set<String> vaultPending = Collections.synchronizedSet(new HashSet<String>());

    private SharedPreferences vaultPrefs() {
        return getSharedPreferences(VAULT_PREFS, MODE_PRIVATE);
    }

    /**
     * The Keystore key: AES-256/GCM, authorised one operation at a time by a fingerprint.
     * Per-use authorisation is what lets store() work at any moment instead of only inside a
     * time window after the phone was unlocked.
     */
    private static SecretKey vaultKey(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(VAULT_KEY_ALIAS)) {
            Key existing = store.getKey(VAULT_KEY_ALIAS, null);
            if (existing instanceof SecretKey) {
                return (SecretKey) existing;
            }
        }
        if (!create) {
            throw new IllegalStateException("no vault key");
        }
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(VAULT_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .build());
        return generator.generateKey();
    }

    /** Drops the old key and makes a new one, so a stored blob never outlives the key that made it. */
    private static SecretKey vaultKeyFresh() throws Exception {
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias(VAULT_KEY_ALIAS)) {
                store.deleteEntry(VAULT_KEY_ALIAS);
            }
        } catch (Throwable ignored) {
        }
        return vaultKey(true);
    }

    private boolean vaultBegin(String id) {
        try {
            return vaultPending.add(id);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Answers the page exactly once per requestId. The key itself is never logged or reported. */
    private void finishVault(final String requestId, final boolean ok, final String keyB64) {
        if (requestId == null) {
            return;
        }
        try {
            if (!vaultPending.remove(requestId)) {
                return;
            }
        } catch (Throwable t) {
            return;
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (webView == null) {
                        return;
                    }
                    String js = "window.__nativeVaultResult(" + JSONObject.quote(requestId) + ", "
                            + (ok ? "true" : "false")
                            + (ok && keyB64 != null ? ", " + JSONObject.quote(keyB64) : "")
                            + ")";
                    webView.evaluateJavascript(js, null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /**
     * Shows the fingerprint sheet bound to the given cipher. The Keystore key authorises exactly
     * this one operation, so the cipher that comes back is the only one that can complete it.
     */
    private void showVaultPrompt(final String requestId, final Cipher cipher,
                                 final boolean storing, final String payload) {
        try {
            if (cipher == null) {
                finishVault(requestId, false, null);
                return;
            }
            if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) {
                finishVault(requestId, false, null);
                return;
            }
            BiometricPrompt prompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            Cipher authorised = cipher;
                            try {
                                if (result != null && result.getCryptoObject() != null
                                        && result.getCryptoObject().getCipher() != null) {
                                    authorised = result.getCryptoObject().getCipher();
                                }
                            } catch (Throwable ignored) {
                            }
                            if (storing) {
                                vaultEncrypt(requestId, authorised, payload);
                            } else {
                                vaultDecrypt(requestId, authorised, payload);
                            }
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            finishVault(requestId, false, null);
                        }

                        @Override
                        public void onAuthenticationFailed() {
                            // One finger did not match: the prompt stays up and the page keeps waiting.
                        }
                    });
            BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(appTitle())
                    .setNegativeButtonText(cancelLabel())
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .setConfirmationRequired(false)
                    .build();
            prompt.authenticate(info, new BiometricPrompt.CryptoObject(cipher));
        } catch (Throwable t) {
            finishVault(requestId, false, null);
        }
    }

    /** Wraps the page's key with the finger-authorised cipher and keeps only the blob. */
    private void vaultEncrypt(final String requestId, final Cipher cipher, final String payload) {
        try {
            io.execute(new Runnable() {
                @Override
                public void run() {
                    boolean ok = false;
                    try {
                        byte[] iv = cipher.getIV();
                        if (iv == null) {
                            iv = new byte[0];
                        }
                        byte[] wrapped = cipher.doFinal(payload.getBytes(StandardCharsets.UTF_8));
                        byte[] out = new byte[1 + iv.length + wrapped.length];
                        out[0] = (byte) iv.length;
                        System.arraycopy(iv, 0, out, 1, iv.length);
                        System.arraycopy(wrapped, 0, out, 1 + iv.length, wrapped.length);
                        ok = vaultPrefs().edit()
                                .putString(VAULT_BLOB, Base64.encodeToString(out, Base64.NO_WRAP))
                                .commit();
                    } catch (Throwable t) {
                        ok = false;
                    }
                    finishVault(requestId, ok, null);
                }
            });
        } catch (Throwable t) {
            finishVault(requestId, false, null);
        }
    }

    /** Unwraps the stored blob with the finger-authorised cipher. */
    private void vaultDecrypt(final String requestId, final Cipher cipher, final String blob) {
        try {
            io.execute(new Runnable() {
                @Override
                public void run() {
                    String key = null;
                    try {
                        byte[] all = Base64.decode(blob, Base64.NO_WRAP);
                        int ivLen = all.length > 0 ? (all[0] & 0xFF) : 0;
                        if (ivLen > 0 && all.length > 1 + ivLen) {
                            byte[] wrapped = new byte[all.length - 1 - ivLen];
                            System.arraycopy(all, 1 + ivLen, wrapped, 0, wrapped.length);
                            key = new String(cipher.doFinal(wrapped), StandardCharsets.UTF_8);
                        }
                    } catch (Throwable t) {
                        key = null;
                    }
                    if (key == null || key.length() == 0) {
                        finishVault(requestId, false, null);
                    } else {
                        finishVault(requestId, true, key);
                    }
                }
            });
        } catch (Throwable t) {
            finishVault(requestId, false, null);
        }
    }

    /**
     * window.NativeVault. The page's AES key is never written anywhere in the clear: a Keystore
     * key wraps it, every use of that key needs a fingerprint, and only the small wrapped blob is
     * kept in this app's private preferences.
     */
    public class NativeVault {

        @JavascriptInterface
        public String available() {
            try {
                if (Build.VERSION.SDK_INT < 23) {
                    return "0";
                }
                int can = BiometricManager.from(MainActivity.this).canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK);
                if (can != BiometricManager.BIOMETRIC_SUCCESS) {
                    return "0";
                }
                vaultKey(true);
                return "1";
            } catch (Throwable t) {
                return "0";
            }
        }

        @JavascriptInterface
        public void store(String requestId, String keyB64) {
            final String id = requestId == null ? "" : requestId;
            final String payload = keyB64 == null ? "" : keyB64;
            if (!vaultBegin(id)) {
                return;
            }
            if (payload.length() == 0) {
                finishVault(id, false, null);
                return;
            }
            try {
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        Cipher cipher = null;
                        try {
                            cipher = Cipher.getInstance("AES/GCM/NoPadding");
                            cipher.init(Cipher.ENCRYPT_MODE, vaultKeyFresh());
                        } catch (Throwable t) {
                            cipher = null;
                        }
                        final Cipher prepared = cipher;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                showVaultPrompt(id, prepared, true, payload);
                            }
                        });
                    }
                });
            } catch (Throwable t) {
                finishVault(id, false, null);
            }
        }

        @JavascriptInterface
        public void retrieve(String requestId) {
            final String id = requestId == null ? "" : requestId;
            if (!vaultBegin(id)) {
                return;
            }
            String blob = null;
            try {
                blob = vaultPrefs().getString(VAULT_BLOB, null);
            } catch (Throwable ignored) {
            }
            if (blob == null || blob.length() == 0) {
                finishVault(id, false, null);
                return;
            }
            final String stored = blob;
            try {
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        Cipher cipher = null;
                        try {
                            byte[] all = Base64.decode(stored, Base64.NO_WRAP);
                            int ivLen = all.length > 0 ? (all[0] & 0xFF) : 0;
                            if (ivLen > 0 && all.length > 1 + ivLen) {
                                byte[] iv = new byte[ivLen];
                                System.arraycopy(all, 1, iv, 0, ivLen);
                                cipher = Cipher.getInstance("AES/GCM/NoPadding");
                                cipher.init(Cipher.DECRYPT_MODE, vaultKey(false),
                                        new GCMParameterSpec(128, iv));
                            }
                        } catch (Throwable t) {
                            cipher = null;
                        }
                        final Cipher prepared = cipher;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                showVaultPrompt(id, prepared, false, stored);
                            }
                        });
                    }
                });
            } catch (Throwable t) {
                finishVault(id, false, null);
            }
        }

        @JavascriptInterface
        public void clear() {
            try {
                vaultPrefs().edit().remove(VAULT_BLOB).commit();
            } catch (Throwable ignored) {
            }
            try {
                KeyStore store = KeyStore.getInstance("AndroidKeyStore");
                store.load(null);
                if (store.containsAlias(VAULT_KEY_ALIAS)) {
                    store.deleteEntry(VAULT_KEY_ALIAS);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void driveResult(final String event, final boolean ok, final String info) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript("window.__maDrive&&window.__maDrive("
                            + JSONObject.quote(event) + "," + ok + ","
                            + JSONObject.quote(info == null ? "" : info) + ")", null);
                }
            }
        });
    }

    private File driveTemp() {
        return new File(getCacheDir(), "drive-backup.tmp");
    }

    private android.content.SharedPreferences drivePrefs() {
        return getSharedPreferences("ma_drive", Context.MODE_PRIVATE);
    }

    private void drivePicked(int resultCode, Intent data, String key) {
        Uri uri = data == null ? null : data.getData();
        if (resultCode != Activity.RESULT_OK || uri == null) {
            driveResult("pick", false, "\u0645\u0627\u0627\u062e\u062a\u0631\u062a\u0634 \u0645\u0643\u0627\u0646");
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            drivePrefs().edit().putString(key, uri.toString()).commit();
            String name = "MyAccounts-backup.mab";
            try (android.database.Cursor cursor = getContentResolver().query(uri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) {
                    name = cursor.getString(0);
                }
            }
            String authority = String.valueOf(uri.getAuthority());
            JSONObject info = new JSONObject();
            info.put("name", name);
            info.put("drive", authority.startsWith("com.google.android.apps.docs"));
            driveResult("pick", true, info.toString());
        } catch (Throwable t) {
            driveResult("pick", false, describe(t));
        }
    }

    private static final String GONE = "GONE";

    /**
     * Returns null on success, GONE when the chosen file was moved or deleted, otherwise the reason.
     * "wt" truncates; a plain "w" can leave the tail of an older file. The result is read back so a
     * cut-off copy is never reported as saved.
     */
    private String writeBackup(File temp, String target) {
        Uri uri = Uri.parse(target);
        String problem = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                try (InputStream in = new FileInputStream(temp);
                     OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    byte[] buffer = new byte[65536];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                }
            } catch (java.io.FileNotFoundException e) {
                return GONE;
            } catch (Throwable t) {
                problem = describe(t);
                continue;
            }
            long written = readBackLength(uri);
            if (written < 0 || written == temp.length()) {
                return null;
            }
            problem = written + " / " + temp.length();
        }
        return problem;
    }

    /** Length of what is stored, or -1 when the provider will not let us read it back. */
    private long readBackLength(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            byte[] buffer = new byte[65536];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) > 0) {
                total += read;
            }
            return total;
        } catch (Throwable t) {
            return -1;
        }
    }

    private void releaseBackup(String key) {
        String saved = drivePrefs().getString(key, null);
        drivePrefs().edit().remove(key).commit();
        if (saved != null) {
            try {
                getContentResolver().releasePersistableUriPermission(Uri.parse(saved),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Writes the already encrypted backup into a file the user chose in the system picker
     * (normally inside Google Drive). No account, key or Google Cloud project is involved.
     */
    public class NativeDrive {

        @JavascriptInterface
        public void pick(final String suggestedName) {
            if (!isTrustedPage()) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/octet-stream");
                        intent.putExtra(Intent.EXTRA_TITLE, suggestedName);
                        startActivityForResult(intent, REQ_DRIVE);
                    } catch (Throwable t) {
                        driveResult("pick", false, describe(t));
                    }
                }
            });
        }

        /** Re-use a backup file that already exists, so syncing never creates a second copy. */
        @JavascriptInterface
        public void pickExisting() {
            if (!isTrustedPage()) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("*/*");
                        startActivityForResult(intent, REQ_DRIVE);
                    } catch (Throwable t) {
                        driveResult("pick", false, describe(t));
                    }
                }
            });
        }

        @JavascriptInterface
        public void load() {
            if (!isTrustedPage()) {
                return;
            }
            io.execute(new Runnable() {
                @Override
                public void run() {
                    String saved = drivePrefs().getString("uri", null);
                    if (saved == null) {
                        driveResult("load", false, "");
                        return;
                    }
                    File temp = driveTemp();
                    try (InputStream in = getContentResolver().openInputStream(Uri.parse(saved));
                         OutputStream out = new FileOutputStream(temp)) {
                        byte[] buffer = new byte[65536];
                        int read;
                        while ((read = in.read(buffer)) > 0) {
                            out.write(buffer, 0, read);
                        }
                    } catch (Throwable t) {
                        driveResult("load", false, describe(t));
                        return;
                    }
                    driveResult("load", true, String.valueOf(temp.length()));
                }
            });
        }

        @JavascriptInterface
        public String read(int offset, int length) {
            if (!isTrustedPage() || offset < 0 || length <= 0 || length > 1048576) {
                return "";
            }
            try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(driveTemp(), "r")) {
                int count = (int) Math.min(length, file.length() - offset);
                if (count <= 0) {
                    return "";
                }
                byte[] buffer = new byte[count];
                file.seek(offset);
                file.readFully(buffer);
                return android.util.Base64.encodeToString(buffer, android.util.Base64.NO_WRAP);
            } catch (Throwable t) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean begin() {
            if (!isTrustedPage()) {
                return false;
            }
            File temp = driveTemp();
            return !temp.exists() || temp.delete();
        }

        @JavascriptInterface
        public boolean append(String base64) {
            if (!isTrustedPage() || base64 == null) {
                return false;
            }
            try (OutputStream out = new FileOutputStream(driveTemp(), true)) {
                out.write(android.util.Base64.decode(base64, android.util.Base64.DEFAULT));
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public void commit() {
            if (!isTrustedPage()) {
                return;
            }
            io.execute(new Runnable() {
                @Override
                public void run() {
                    String saved = drivePrefs().getString("uri", null);
                    File temp = driveTemp();
                    if (saved == null || temp.length() == 0) {
                        driveResult("write", false, "\u0627\u062e\u062a\u0627\u0631 \u0645\u0643\u0627\u0646 \u0627\u0644\u0646\u0633\u062e\u0629 \u0645\u0646 \u062c\u062f\u064a\u062f");
                        return;
                    }
                    String problem = writeBackup(temp, saved);
                    String second = drivePrefs().getString("uri2", null);
                    String secondProblem = second == null ? null : writeBackup(temp, second);
                    String note = "";
                    if (GONE.equals(problem) && second != null && secondProblem == null) {
                        // the first file is gone but the other one is saved: it becomes the main file
                        releaseBackup("uri");
                        drivePrefs().edit().putString("uri", second).remove("uri2").commit();
                        problem = null;
                        note = "PROMOTED";
                    } else if (problem == null && GONE.equals(secondProblem)) {
                        releaseBackup("uri2");
                        secondProblem = null;
                        note = "COPYGONE";
                    }
                    if (problem != null || secondProblem != null) {
                        driveResult("write", false, GONE.equals(problem) ? GONE
                                : "\u0627\u0644\u0645\u0644\u0641 \u0645\u0627 \u0627\u062a\u0643\u062a\u0628\u0634 \u0643\u0627\u0645\u0644\u060c \u062d\u0627\u0648\u0644 \u062a\u0627\u0646\u064a: "
                                        + (problem != null ? problem : secondProblem));
                        return;
                    }
                    temp.delete();
                    driveResult("write", true, note);
                }
            });
        }

        @JavascriptInterface
        public void forget() {
            if (!isTrustedPage()) {
                return;
            }
            releaseBackup("uri");
            releaseBackup("uri2");
        }

        /** A second file, kept identical to the first (for example one on the phone, one in Drive). */
        @JavascriptInterface
        public void pickCopy(final String suggestedName) {
            if (!isTrustedPage()) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/octet-stream");
                        intent.putExtra(Intent.EXTRA_TITLE, suggestedName);
                        startActivityForResult(intent, REQ_DRIVE_COPY);
                    } catch (Throwable t) {
                        driveResult("pick", false, describe(t));
                    }
                }
            });
        }

        @JavascriptInterface
        public void forgetCopy() {
            if (!isTrustedPage()) {
                return;
            }
            releaseBackup("uri2");
        }
    }

    /** Keeps the backup token and key encrypted under an Android Keystore key. */
    public class NativeSecret {

        private javax.crypto.SecretKey key() throws Exception {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            java.security.Key existing = store.getKey("ma_backup_secret", null);
            if (existing != null) {
                return (javax.crypto.SecretKey) existing;
            }
            javax.crypto.KeyGenerator generator = javax.crypto.KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new android.security.keystore.KeyGenParameterSpec.Builder("ma_backup_secret",
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build());
            return generator.generateKey();
        }

        @JavascriptInterface
        public boolean put(String name, String value) {
            if (!isTrustedPage() || name == null) {
                return false;
            }
            try {
                android.content.SharedPreferences prefs = getSharedPreferences("ma_secret", Context.MODE_PRIVATE);
                if (value == null || value.length() == 0) {
                    return prefs.edit().remove(name).commit();
                }
                javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key());
                String packed = android.util.Base64.encodeToString(cipher.getIV(), android.util.Base64.NO_WRAP) + ":"
                        + android.util.Base64.encodeToString(cipher.doFinal(value.getBytes("UTF-8")),
                                android.util.Base64.NO_WRAP);
                return prefs.edit().putString(name, packed).commit();
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public String get(String name) {
            if (!isTrustedPage() || name == null) {
                return "";
            }
            try {
                String packed = getSharedPreferences("ma_secret", Context.MODE_PRIVATE).getString(name, null);
                if (packed == null) {
                    return "";
                }
                String[] parts = packed.split(":");
                javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key(), new javax.crypto.spec.GCMParameterSpec(
                        128, android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP)));
                return new String(cipher.doFinal(android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)),
                        "UTF-8");
            } catch (Throwable t) {
                return "";
            }
        }
    }

    public class NativeBridge {

        @JavascriptInterface
        public String version() {
            return "1";
        }

        /**
         * Draws the page on the CPU instead of the GPU. Used on screens full of cards, where some
         * phones leave parts of the cards undrawn.
         */
        /** The page tells us its background so the status and navigation bars match it. */
        @JavascriptInterface
        public void setBars(final String hex) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        paintBars(Color.parseColor(hex));
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void setSoftRender(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        int type = on ? View.LAYER_TYPE_SOFTWARE : View.LAYER_TYPE_NONE;
                        if (webView != null && webView.getLayerType() != type) {
                            webView.setLayerType(type, null);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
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

        private final ArrayList<Uri> shareBatch = new ArrayList<>();

        /** One picture of a multi-selection. 1 written and verified, 0 failed, -1 permission asked. */
        @JavascriptInterface
        public int saveImageSync(String dataUrl, String filename) {
            try {
                if (!isTrustedPage() || dataUrl == null || dataUrl.length() > IMAGE_MAX_CHARS
                        || !dataUrl.startsWith("data:image/")) {
                    return 0;
                }
                if (Build.VERSION.SDK_INT < 29
                        && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                                    REQ_WRITE_STORAGE);
                        }
                    });
                    return -1;
                }
                Decoded decoded = decodeDataUrl(dataUrl, filename, false);
                if (decoded == null) {
                    return 0;
                }
                String failure = Build.VERSION.SDK_INT >= 29
                        ? tryMediaStore(decoded, "saveImage", false, Environment.DIRECTORY_PICTURES + "/" + ALBUM)
                        : writeLegacy(decoded, "saveImage", Environment.DIRECTORY_PICTURES);
                return failure == null ? 1 : 0;
            } catch (Throwable t) {
                return 0;
            }
        }

        @JavascriptInterface
        public synchronized void shareBegin() {
            shareBatch.clear();
        }

        @JavascriptInterface
        public synchronized boolean shareAdd(String dataUrl, String filename) {
            try {
                if (!isTrustedPage() || dataUrl == null || dataUrl.length() > IMAGE_MAX_CHARS
                        || !dataUrl.startsWith("data:image/")) {
                    return false;
                }
                Decoded decoded = decodeDataUrl(dataUrl, filename, false);
                if (decoded == null) {
                    return false;
                }
                File file = writeToCache(decoded);
                shareBatch.add(FileProvider.getUriForFile(MainActivity.this,
                        getPackageName() + PROVIDER_SUFFIX, file));
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        /** Hands every picture added since shareBegin to one system share sheet. */
        @JavascriptInterface
        public synchronized boolean shareSend() {
            if (!isTrustedPage() || shareBatch.isEmpty()) {
                return false;
            }
            try {
                Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE);
                send.setType("image/*");
                send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(shareBatch));
                ClipData clip = ClipData.newRawUri(null, shareBatch.get(0));
                for (int i = 1; i < shareBatch.size(); i++) {
                    clip.addItem(new ClipData.Item(shareBatch.get(i)));
                }
                send.setClipData(clip);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                final Intent chooser = Intent.createChooser(send,
                        "\u0645\u0634\u0627\u0631\u0643\u0629 \u0627\u0644\u0635\u0648\u0631");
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
                shareBatch.clear();
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        /** A backup of any size arrives in pieces and is written straight to a temporary file. */
        @JavascriptInterface
        public synchronized boolean beginSave(String filename) {
            closeChunked();
            if (Build.VERSION.SDK_INT < 29 || !isTrustedPage()) {
                return false;
            }
            try {
                chunkFile = File.createTempFile("backup", ".part", getCacheDir());
                chunkOut = new FileOutputStream(chunkFile);
                return true;
            } catch (Throwable t) {
                closeChunked();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean appendSave(String base64) {
            try {
                if (chunkOut == null || base64 == null) {
                    return false;
                }
                chunkOut.write(android.util.Base64.decode(base64, android.util.Base64.DEFAULT));
                return true;
            } catch (Throwable t) {
                closeChunked();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean finishSave(String unused, final String filename) {
            final File source = chunkFile;
            final OutputStream out = chunkOut;
            chunkFile = null;
            chunkOut = null;
            if (source == null || out == null) {
                notifyResult("finishSave", false, null, "no data", null, null);
                return false;
            }
            try {
                out.close();
            } catch (Throwable t) {
                notifyResult("finishSave", false, null, "write: " + describe(t), null, null);
                return false;
            }
            io.execute(new Runnable() {
                @Override
                public void run() {
                    publishDownload(source, filename);
                }
            });
            return true;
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

    private File chunkFile;
    private OutputStream chunkOut;

    private void closeChunked() {
        try {
            if (chunkOut != null) {
                chunkOut.close();
            }
        } catch (Throwable ignored) {
        }
        if (chunkFile != null) {
            chunkFile.delete();
        }
        chunkOut = null;
        chunkFile = null;
    }

    /** Copies the finished temporary file into Downloads and checks the size that landed. */
    private void publishDownload(File source, String filename) {
        ContentResolver resolver = getContentResolver();
        Uri uri = null;
        String name = filename == null ? "myaccounts-backup.json"
                : filename.replaceAll("[\\\\/:*?\"<>|]", "_");
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, name);
            values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + ALBUM);
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            uri = resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
            if (uri == null) {
                throw new IOException("insert returned null");
            }
            long total = 0;
            byte[] buffer = new byte[65536];
            try (java.io.InputStream in = new java.io.FileInputStream(source);
                 OutputStream os = resolver.openOutputStream(uri)) {
                int read;
                while ((read = in.read(buffer)) > 0) {
                    os.write(buffer, 0, read);
                    total += read;
                }
            }
            if (total != source.length()) {
                throw new IOException("size mismatch");
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            resolver.update(uri, done, null, null);
            notifyResult("finishSave", true, uri.toString(), null, "mediastore", null);
        } catch (Throwable t) {
            if (uri != null) {
                try {
                    resolver.delete(uri, null, null);
                } catch (Throwable ignored) {
                }
            }
            notifyResult("finishSave", false, null, "save: " + describe(t), null, null);
        } finally {
            source.delete();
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

    /**
     * Answers every web request from the APK's assets; nothing goes to the network. The page keeps
     * its old https address on purpose: localStorage and IndexedDB are tied to that origin, so the
     * accounts saved by earlier versions stay where the app can read them.
     */
    private WebResourceResponse serveBundled(Uri uri) {
        String scheme = uri == null ? null : uri.getScheme();
        if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
            return null;
        }
        // The one address the page may reach: the encrypted backup, over HTTPS only.
        if ("https".equalsIgnoreCase(scheme) && ("api.github.com".equalsIgnoreCase(uri.getHost())
                || "www.googleapis.com".equalsIgnoreCase(uri.getHost()))) {
            return null;
        }
        String path = uri.getPath();
        if (HOME_HOST.equalsIgnoreCase(uri.getHost()) && path != null
                && path.startsWith(HOME_PATH) && !path.contains("..")) {
            String name = path.substring(HOME_PATH.length());
            if (name.isEmpty()) {
                name = "index.html";
            }
            try {
                return new WebResourceResponse(bundledMime(name), "utf-8", getAssets().open("web/" + name));
            } catch (IOException missing) {
                // falls through to the 404 below
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    private static String bundledMime(String name) {
        if (name.endsWith(".html")) {
            return "text/html";
        }
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".woff2")) {
            return "font/woff2";
        }
        if (name.endsWith(".webmanifest")) {
            return "application/manifest+json";
        }
        return "application/octet-stream";
    }

    private void showOffline(WebView view) {
        try {
            view.loadDataWithBaseURL(null, ERROR_HTML, "text/html", "utf-8", null);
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
        if (requestCode == REQ_DRIVE) {
            drivePicked(resultCode, data, "uri");
            return;
        }
        if (requestCode == REQ_DRIVE_COPY) {
            drivePicked(resultCode, data, "uri2");
            return;
        }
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
        if (webView == null) {
            moveTaskToBack(true);
            return;
        }
        // The page knows which screen it is on; browser history does not say reliably.
        webView.evaluateJavascript("window.__maBack?window.__maBack():'none'",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if ("\"handled\"".equals(value)) {
                            return;
                        }
                        if (!"\"root\"".equals(value) && webView.canGoBack()) {
                            webView.goBack();
                            return;
                        }
                        leaveFromHome();
                    }
                });
    }

    private long lastRootBack;

    /**
     * On the first screen one swipe only warns. The second one sends the app to the
     * background instead of closing it, so coming back does not reload everything.
     */
    private void leaveFromHome() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastRootBack < 2500) {
            lastRootBack = 0;
            moveTaskToBack(true);
            return;
        }
        lastRootBack = now;
        android.widget.Toast.makeText(this,
                "\u0627\u0633\u062d\u0628 \u062a\u0627\u0646\u064a \u0644\u0644\u062e\u0631\u0648\u062c",
                android.widget.Toast.LENGTH_SHORT).show();
    }

    /**
     * Nothing in the page may run while the app is in the background. Without this the WebView
     * keeps its timers and animations going after he leaves the app, which is what drains the
     * battery: the page ticks a 500 ms interval and re-renders on every tick.
     */
    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (webView != null) {
                // Write any pending change before the page is frozen.
                webView.evaluateJavascript("window.__maFlush&&window.__maFlush()", null);
                webView.onPause();
                webView.pauseTimers();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Some phones keep WebView apps at 60 Hz; ask for the fastest mode at the same resolution. */
    private void preferHighestRefreshRate() {
        try {
            android.view.Display display = getWindowManager().getDefaultDisplay();
            android.view.Display.Mode current = display.getMode();
            android.view.Display.Mode best = current;
            for (android.view.Display.Mode mode : display.getSupportedModes()) {
                if (mode.getPhysicalWidth() == current.getPhysicalWidth()
                        && mode.getPhysicalHeight() == current.getPhysicalHeight()
                        && mode.getRefreshRate() > best.getRefreshRate()) {
                    best = mode;
                }
            }
            android.view.WindowManager.LayoutParams attrs = getWindow().getAttributes();
            if (attrs.preferredDisplayModeId != best.getModeId()) {
                attrs.preferredDisplayModeId = best.getModeId();
                getWindow().setAttributes(attrs);
            }
        } catch (Throwable ignored) {
            // Keeping the system's choice is fine.
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        preferHighestRefreshRate();
        try {
            if (webView != null) {
                webView.resumeTimers();
                webView.onResume();
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            if (webView != null) {
                webView.stopLoading();
            }
        } catch (Throwable ignored) {
        }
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
            if (root != null) {
                root.removeCallbacks(splashTimeout);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (io != null) {
                io.shutdownNow();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (webView != null) {
                webView.stopLoading();
                webView.pauseTimers();
                webView.setWebChromeClient(null);
                webView.setWebViewClient(null);
                webView.destroy();
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
