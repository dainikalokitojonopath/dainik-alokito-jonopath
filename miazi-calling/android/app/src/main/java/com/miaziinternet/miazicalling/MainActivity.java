package com.miaziinternet.miazicalling;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int MEDIA_PERMISSION_REQUEST = 42;
    private static final int CONTACTS_PERMISSION_REQUEST = 43;
    private WebView webView;
    private PermissionRequest pendingRequest;\n    private String[] pendingResources = new String[0];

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
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new ContactsBridge(), "MiaziContacts");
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
                        pendingRequest = null;\n                        request.grant(request.getResources());
                    }
                });
            }
        });
        setContentView(webView);
        webView.loadUrl("https://dainikalokitojonopath.github.io/dainik-alokito-jonopath/miazi-calling/");
    }

    private class ContactsBridge {
        @JavascriptInterface
        public void pickContacts() {
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, CONTACTS_PERMISSION_REQUEST);
                } else {
                    sendContactsToPage();
                }
            });
        }
    }

    private void sendContactsToPage() {
        JSONArray list = new JSONArray();
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            );
            if (cursor != null) {
                int nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
                int numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                while (cursor.moveToNext()) {
                    JSONObject item = new JSONObject();
                    item.put("name", nameCol >= 0 ? cursor.getString(nameCol) : "");
                    item.put("phone", numberCol >= 0 ? cursor.getString(numberCol) : "");
                    list.put(item);
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "কন্ট্যাক্ট পড়া যায়নি।", Toast.LENGTH_LONG).show();
        } finally {
            if (cursor != null) cursor.close();
        }
        final String payload = list.toString();
        runOnUiThread(() -> webView.evaluateJavascript(
            "window.onMiaziContacts && window.onMiaziContacts(" + JSONObject.quote(payload) + ");", null
        ));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CONTACTS_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                sendContactsToPage();
            } else {
                webView.evaluateJavascript("window.onMiaziContactsDenied && window.onMiaziContactsDenied()", null);
            }
            return;
        }
        if (requestCode == MEDIA_PERMISSION_REQUEST && pendingRequest != null) {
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