package com.tabaqbaha.jaras;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class MainActivity extends Activity {
  private FrameLayout root; private View setup; private ValueCallback<Uri[]> pickCb;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); Web.act = this;
    root = new FrameLayout(this); root.setFitsSystemWindows(true); root.setBackgroundColor(0xFF4D281F); setContentView(root);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    BellService.start(this); if (Web.view != null) attach(); handle(getIntent());
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handle(i); }
  @Override protected void onResume() { super.onResume(); Web.act = this; BellService.start(this); steps(); }
  @Override protected void onStop() { super.onStop(); if (!BellService.isRinging()) lockScreen(false); }
  @Override protected void onDestroy() { if (Web.act == this) { Web.act = null; if (Web.view != null && Web.view.getParent() == root) { root.removeView(Web.view); Web.wrap.setBaseContext(getApplicationContext()); } } super.onDestroy(); }
  @Override public void onBackPressed() { moveTaskToBack(true); }

  void attach() {
    if (isFinishing()) return;
    WebView v = Web.get(this); Web.wrap.setBaseContext(this);
    ViewGroup p = (ViewGroup) v.getParent(); if (p == root) return; if (p != null) p.removeView(v);
    root.addView(v, 0, new FrameLayout.LayoutParams(-1, -1)); v.requestFocus();
  }
  void lockScreen(boolean on) {
    if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(on); setTurnScreenOn(on); }
    else { int f = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON; if (on) getWindow().addFlags(f); else getWindow().clearFlags(f); }
  }
  private void handle(Intent i) {
    String d = i == null ? null : i.getStringExtra("do"); if (d == null) return; i.removeExtra("do");
    if (d.equals("ring") || d.equals("ans")) lockScreen(true);
    if (d.equals("ans")) Web.js("window.__nat&&__nat('ans')");
  }

  boolean pick(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams p) {
    if (pickCb != null) pickCb.onReceiveValue(null); pickCb = cb;
    try { startActivityForResult(p.createIntent(), 5); return true; } catch (Exception e) { pickCb = null; return false; }
  }
  @Override protected void onActivityResult(int q, int r, Intent d) { if (q == 5 && pickCb != null) { pickCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r, d)); pickCb = null; } }
  @Override public void onRequestPermissionsResult(int q, String[] p, int[] g) {
    for (int i = 0; i < p.length; i++) if (i < g.length && g[i] != 0) Web.prefs(this).edit().putBoolean("no_" + p[i], !shouldShowRequestPermissionRationale(p[i])).apply();
    BellService.start(this); steps();
  }

  // ---- التجهيز الإجباري: ما يدخل التطبيق إلا بعد كل الصلاحيات
  private boolean notif() { return Build.VERSION.SDK_INT < 24 || ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled(); }
  private boolean mic() { return Web.has(this, Manifest.permission.RECORD_AUDIO); }
  private boolean power() { return ((PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName()); }
  private boolean full() { return Build.VERSION.SDK_INT < 34 || ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).canUseFullScreenIntent(); }
  private boolean picky() { return Build.MANUFACTURER.toLowerCase().matches(".*(xiaomi|redmi|poco|huawei|honor|oppo|realme|vivo|oneplus|tecno|infinix|itel).*"); }
  private boolean auto() { return !picky() || Web.prefs(this).getBoolean("auto", false); }
  private void ask(String p) {
    if (Web.prefs(this).getBoolean("no_" + p, false)) startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    else requestPermissions(new String[]{p}, 7);
  }
  private void go(String action) { try { startActivity(new Intent(action, Uri.parse("package:" + getPackageName()))); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } }
  private int dp(int x) { return Math.round(x * getResources().getDisplayMetrics().density); }

  private void steps() {
    if (setup != null) { root.removeView(setup); setup = null; }
    if (notif() && mic() && power() && full() && auto()) return;
    ScrollView s = new ScrollView(this); s.setBackgroundColor(0xFF4D281F); s.setFillViewport(true); s.setClickable(true);
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setPadding(dp(22), dp(28), dp(22), dp(28)); l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    text(l, "🔔 جهّز جوالك للرنين", 25, true); text(l, "اضغط كل زر ووافق. بعدها يدخلك التطبيق لحاله\nTap each button and allow", 16, false);
    row(l, notif(), "الإشعارات · Notifications", new Runnable() { public void run() { if (Build.VERSION.SDK_INT >= 33) ask(Manifest.permission.POST_NOTIFICATIONS); else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())); } });
    row(l, mic(), "المايك للمكالمات · Microphone", new Runnable() { public void run() { ask(Manifest.permission.RECORD_AUDIO); } });
    row(l, power(), "العمل في الخلفية · Battery: unrestricted", new Runnable() { @SuppressLint("BatteryLife") public void run() { go(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS); } });
    if (Build.VERSION.SDK_INT >= 34) row(l, full(), "شاشة الاتصال الكاملة · Full screen calls", new Runnable() { public void run() { go("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT"); } });
    if (picky()) { row(l, auto(), "التشغيل التلقائي · Autostart", new Runnable() { public void run() { Web.prefs(MainActivity.this).edit().putBoolean("auto", true).apply(); autostart(); } });
      text(l, "في الصفحة اللي تفتح: فعّل «التشغيل التلقائي» لتطبيق باها، والبطارية «بدون قيود»", 14, false); }
    s.addView(l); setup = s; root.addView(s, new FrameLayout.LayoutParams(-1, -1));
  }
  private void autostart() {
    String[][] k = {{"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"}, {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"}, {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"}, {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"}};
    for (String[] x : k) try { startActivity(new Intent().setComponent(new ComponentName(x[0], x[1]))); return; } catch (Exception e) { }
    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
  }
  private void text(LinearLayout l, String t, int sp, boolean bold) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(Color.WHITE); v.setGravity(Gravity.CENTER); if (bold) v.setTypeface(Typeface.DEFAULT_BOLD); v.setPadding(0, dp(4), 0, dp(12)); l.addView(v, new LinearLayout.LayoutParams(-1, -2)); }
  private void row(LinearLayout l, boolean ok, String t, final Runnable r) {
    Button v = new Button(this); v.setAllCaps(false); v.setText((ok ? "✅  " : "👈  ") + t); v.setTextSize(17); v.setTypeface(Typeface.DEFAULT_BOLD); v.setTextColor(ok ? 0xFFFFFFFF : 0xFF2A1D05); v.setEnabled(!ok);
    GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(16)); g.setColor(ok ? 0xFF0D7A33 : 0xFFE5B120); v.setBackground(g);
    v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { r.run(); } });
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(62)); p.setMargins(0, dp(7), 0, dp(7)); l.addView(v, p);
  }
}
