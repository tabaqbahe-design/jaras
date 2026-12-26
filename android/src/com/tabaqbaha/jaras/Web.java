package com.tabaqbaha.jaras;

import android.annotation.SuppressLint;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;

/** صفحة واحدة حية تبقى شغالة داخل الخدمة حتى لو انقفلت الشاشة أو انسحب التطبيق. */
final class Web {
  static final String HOST = "tabaqbahe-design.github.io", BASE = "https://" + HOST + "/jaras/";
  static WebView view;
  static MutableContextWrapper wrap;
  static MainActivity act;
  private static long wait = 500;
  private static final Handler H = new Handler(Looper.getMainLooper());

  static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("baha", 0); }

  static boolean ours(Uri u) { return u != null && "https".equals(u.getScheme()) && HOST.equals(u.getHost()) && String.valueOf(u.getPath()).startsWith("/jaras"); }

  @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
  static WebView get(Context c) {
    if (view != null) return view;
    final Context app = c.getApplicationContext();
    wrap = new MutableContextWrapper(app);
    final WebView v = new WebView(wrap) {
      // تبقى "ظاهرة" دايم عشان المؤقتات والاتصال ما تتوقف في الخلفية
      @Override protected void onWindowVisibilityChanged(int x) { super.onWindowVisibilityChanged(View.VISIBLE); }
    };
    WebSettings s = v.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setTextZoom(100);
    s.setUserAgentString(s.getUserAgentString() + " BahaApp/" + ver(app));
    if (Build.VERSION.SDK_INT >= 26) v.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
    v.setBackgroundColor(0xFFFAF4EA);
    v.addJavascriptInterface(new Bridge(app), "BahaApp");
    v.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
        if (ours(r.getUrl())) return false;
        String sc = String.valueOf(r.getUrl().getScheme());
        if (r.isForMainFrame() && (sc.equals("https") || sc.equals("tel") || sc.equals("whatsapp"))) open(app, r.getUrl());
        return true;
      }
      @Override public void onPageFinished(WebView w, String url) {
        Uri u = Uri.parse(url);
        if (ours(u) && u.getQueryParameter("app") != null) prefs(app).edit().putString("app", u.getQueryParameter("app")).apply();
      }
      @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
        if (r.isForMainFrame()) H.postDelayed(new Runnable() { public void run() { if (view == v) v.loadUrl(start(app)); } }, 5000);
      }
      @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) {
        if (view == v) { view = null; ViewGroup p = (ViewGroup) v.getParent(); if (p != null) p.removeView(v); v.destroy(); BellService.silence();
          H.postDelayed(new Runnable() { public void run() { get(app); if (act != null) act.attach(); } }, wait); wait = Math.min(60000, wait * 2); }
        return true;
      }
    });
    v.setWebChromeClient(new WebChromeClient() {
      @Override public void onPermissionRequest(final PermissionRequest r) {
        boolean mic = false;
        for (String x : r.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x)) mic = true;
        if (mic && ours(Uri.parse(r.getOrigin() + "jaras/")) && has(app, android.Manifest.permission.RECORD_AUDIO)) r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        else r.deny();
      }
      @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) { return act != null && act.pick(cb, p); }
    });
    view = v;
    v.loadUrl(start(app));
    return v;
  }

  static String start(Context c) {
    String a = prefs(c).getString("app", "waiter");
    return BASE + "?app=" + (a.matches("owner|cashier|control|waiter") ? a : "waiter");
  }
  static void js(final String code) { H.post(new Runnable() { public void run() { if (view != null) view.evaluateJavascript(code, null); } }); }
  static boolean has(Context c, String p) { return c.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED; }
  static void open(Context c, Uri u) { try { c.startActivity(new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { } }
  static int ver(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception e) { return 1; } }

  /** ما يقدر الموقع يطلبه من الجوال. */
  static final class Bridge {
    private final Context c;
    Bridge(Context c) { this.c = c; }
    private static String cut(String s, int n) { s = s == null ? "" : s; return s.length() > n ? s.substring(0, n) : s; }
    @JavascriptInterface public int version() { return ver(c); }
    @JavascriptInterface public void ring(String kind, String title, String text) { BellService.ring(cut(kind, 8), cut(title, 80), cut(text, 200), 0); }
    @JavascriptInterface public void beep(String kind, String title, String text) { BellService.ring(cut(kind, 8), cut(title, 80), cut(text, 200), 7000); }
    @JavascriptInterface public void stop() { BellService.silence(); }
    @JavascriptInterface public void call(boolean on) { BellService.call(on); }
    @JavascriptInterface public void test() { BellService.test(); }
  }
}
