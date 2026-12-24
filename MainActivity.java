package uz.ibrohim.tv;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;

public class MainActivity extends Activity {
  WebView web; FrameLayout root; View full; WebChromeClient.CustomViewCallback fullCb;
  ValueCallback<Uri[]> pick; volatile boolean playing; boolean inPip; OutputStream out;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    root = new FrameLayout(this); web = new WebView(this);
    root.setBackgroundColor(Color.BLACK); web.setBackgroundColor(Color.BLACK);
    root.addView(web, -1, -1); setContentView(root);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true);
    s.setAllowFileAccess(true); s.setAllowFileAccessFromFileURLs(true); s.setAllowUniversalAccessFromFileURLs(true);
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setTextZoom(100); s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
    web.addJavascriptInterface(new Bridge(), "IB");
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if ("file".equals(u.getScheme())) return false;
        try {
          Intent i = "intent".equals(u.getScheme()) ? Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, u);
          i.addCategory(Intent.CATEGORY_BROWSABLE); i.setComponent(null); i.setSelector(null);
          startActivity(i);
        } catch (Exception e) { }
        return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
      @Override public void onShowCustomView(View v, CustomViewCallback c) {
        full = v; fullCb = c; root.addView(v, -1, -1); web.setVisibility(View.GONE);
        setRequestedOrientation(6); bars(false);
      }
      @Override public void onHideCustomView() {
        if (full == null) return;
        root.removeView(full); full = null; web.setVisibility(View.VISIBLE);
        setRequestedOrientation(-1); bars(true); fullCb.onCustomViewHidden();
      }
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> c, FileChooserParams p) {
        if (pick != null) pick.onReceiveValue(null);
        pick = c;
        startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*"), 1);
        return true;
      }
      @Override public void onPermissionRequest(PermissionRequest r) {
        if (checkSelfPermission("android.permission.RECORD_AUDIO") == 0) r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        else { requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 2); r.deny(); }
      }
    });
    web.loadUrl("file:///android_asset/index.html");
  }
  void js(String c) { web.evaluateJavascript(c, null); }
  void bars(boolean show) { getWindow().getDecorView().setSystemUiVisibility(show ? 0 : View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY); }
  void pip() {
    if (Build.VERSION.SDK_INT >= 26) try { enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16, 9)).build()); } catch (Exception e) { }
  }
  @Override public void onBackPressed() {
    if (full != null) js("document.exitFullscreen()"); else js("window.__back?__back():history.back()");
  }
  @Override protected void onUserLeaveHint() { if (playing) pip(); }
  @Override public void onPictureInPictureModeChanged(boolean in, Configuration c) { inPip = in; js("__pip(" + in + ")"); }
  @Override protected void onStop() { super.onStop(); if (inPip) js("document.querySelectorAll('video').forEach(v=>v.pause())"); }
  @Override protected void onActivityResult(int q, int res, Intent d) {
    if (q == 1 && pick != null) { pick.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, d)); pick = null; }
  }
  @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
  void say(String t) { runOnUiThread(() -> Toast.makeText(this, t, Toast.LENGTH_LONG).show()); }

  class Bridge {
    @JavascriptInterface public void exit() { runOnUiThread(() -> finish()); }
    @JavascriptInterface public void pip() { runOnUiThread(() -> MainActivity.this.pip()); }
    @JavascriptInterface public void playing(boolean p) { playing = p; }
    @JavascriptInterface public void cast() {
      runOnUiThread(() -> { try { startActivity(new Intent("android.settings.CAST_SETTINGS")); } catch (Exception e) { say("Telefoningizda Smart View / Ekran uzatishni yoqing"); } });
    }
    @JavascriptInterface public void copy(String t) {
      ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("IB", t));
    }
    @JavascriptInterface public synchronized void save(String name, String data, boolean first, boolean last) {
      try {
        if (first) {
          if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put("_display_name", name); v.put("relative_path", "Download/IbrohimTV");
            out = getContentResolver().openOutputStream(getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v));
          } else out = new FileOutputStream(new File(getExternalFilesDir(null), name));
        }
        out.write(Base64.decode(data, Base64.DEFAULT));
        if (last) { out.close(); say("Saqlandi: " + name); }
      } catch (Exception e) { say("Saqlashda xato"); }
    }
  }
}
