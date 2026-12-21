package com.miaziinternet.miazicalling;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;\nimport android.database.Cursor;\nimport android.provider.ContactsContract;\nimport android.webkit.JavascriptInterface;\nimport org.json.JSONArray;\nimport org.json.JSONObject;
import android.os.Bundle;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int MEDIA_PERMISSION_REQUEST = 42;\n    private static final int CONTACTS_PERMISSION_REQUEST = 43;
    private WebView webView;
    private PermissionRequest pendingRequest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        webView.setBackgroundColor(0xFF091827);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        webView.setWebViewClient(new WebViewClient());\n        webView.addJavascriptInterface(new ContactsBridge(), "MiaziContacts");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    String origin = request.getOrigin().toString();
                    if (!origin.startsWith("https://dainikalokitojonopath.github.io/")) {
                        request.deny();
                        return;
                    }
                    pendingRequest = request;
                    boolean needsAudio = false;
                    boolean needsVideo = false;
                    for (String resource : request.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) needsAudio = true;
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) needsVideo = true;
                    }
                    if ((needsAudio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) ||
                        (needsVideo && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)) {
                        String[] permissions = needsAudio && needsVideo
                            ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA}
                            : needsAudio ? new String[]{Manifest.permission.RECORD_AUDIO}
                            : new String[]{Manifest.permission.CAMERA};
                        requestPermissions(permissions, MEDIA_PERMISSION_REQUEST);
                    } else {
                        request.grant(request.getResources());
                    }
                });
            }
        });
        setContentView(webView);
        webView.loadUrl("https://dainikalokitojonopath.github.io/dainik-alokito-jonopath/miazi-calling/");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CONTACTS_PERMISSION_REQUEST) {\n            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) sendContactsToPage();\n            else webView.evaluateJavascript("window.onMiaziContacts && window.onMiaziContacts(\\"[]\\")", null);\n            return;\n        }\n        if (requestCode == MEDIA_PERMISSION_REQUEST && pendingRequest != null) {
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) granted &= result == PackageManager.PERMISSION_GRANTED;
            if (granted) pendingRequest.grant(pendingRequest.getResources());
            else {
                pendingRequest.deny();
                Toast.makeText(this, "কলের জন্য মাইক্রোফোন/ক্যামেরার অনুমতি প্রয়োজন।", Toast.LENGTH_LONG).show();
            }
            pendingRequest = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
        }
        super.onDestroy();
    }
}
