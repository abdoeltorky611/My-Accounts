package com.abdo.myaccounts;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.util.Locale;

public class MainActivity extends Activity {

    private static final String HOME_URL = "https://abdoeltorky611.github.io/my-accounts-preview/";
    private static final String HOME_HOST = "abdoeltorky611.github.io";
    private static final String BG = "#F7F4FF";
    private static final int REQ_FILE_CHOOSER = 1001;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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
            settings.setUserAgentString(userAgent + " MyAccountsAndroid/1.0");
        }

        CookieManager.getInstance().setAcceptCookie(true);

        webView.setBackgroundColor(Color.parseColor(BG));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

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
                if (url != null) {
                    openExternally(Uri.parse(url));
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        }
        if (webView.getUrl() == null) {
            webView.loadUrl(HOME_URL);
        }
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
        if (webView != null) {
            webView.setWebChromeClient(null);
            webView.destroy();
        }
        super.onDestroy();
    }
}
