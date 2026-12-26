package com.tabaqbaha.jaras;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.net.wifi.WifiManager;
import android.os.*;

/** خدمة دائمة: تبقي الخط مفتوح، وترن بصوت المنبه على أعلى مستوى. */
public class BellService extends Service {
  static final int LIVE = 1, RING = 2;
  static final long MAX = 5 * 60000;
  private static final Handler H = new Handler(Looper.getMainLooper());
  private static BellService me;
  private PowerManager.WakeLock wake; private WifiManager.WifiLock wifi;
  private MediaPlayer player; private int oldVol = -1; private boolean ringing;
  private final Runnable off = new Runnable() { public void run() { quiet(); } };

  static void start(Context c) {
    Intent i = new Intent(c, BellService.class);
    // من الشاشة: تشغيل عادي بدون مهلة. ومن الخلفية (بعد إعادة التشغيل): لازم خدمة أمامية
    if (c instanceof Activity) try { c.startService(i); return; } catch (Exception e) { }
    try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Exception e) { }
  }
  static void ring(final String kind, final String title, final String text, final long ms) { H.post(new Runnable() { public void run() { if (me != null) me.loud(kind, title, text, ms); } }); }
  static void silence() { H.post(new Runnable() { public void run() { if (me != null) me.quiet(); } }); }
  static void call(final boolean on) { H.post(new Runnable() { public void run() { if (me != null) { if (on) me.quiet(); me.live(on); me.speaker(on); } } }); }
  static void test() { H.postDelayed(new Runnable() { public void run() { if (me != null) me.loud("req", "✅ الرنين شغال", "هكذا يوصلك الطلب والشاشة مقفلة", 8000); } }, 10000); }
  static boolean up() { return me != null; }
  static boolean isRinging() { return me != null && me.ringing; }

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public void onCreate() {
    super.onCreate(); me = this;
    if (Build.VERSION.SDK_INT >= 26) {
      NotificationManager n = getSystemService(NotificationManager.class);
      NotificationChannel a = new NotificationChannel("live", "حالة الاتصال", NotificationManager.IMPORTANCE_LOW); a.setShowBadge(false); n.createNotificationChannel(a);
      NotificationChannel b = new NotificationChannel("ring", "الطلبات والمكالمات", NotificationManager.IMPORTANCE_HIGH);
      b.setSound(null, null); b.enableVibration(false); b.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC); b.setBypassDnd(true); n.createNotificationChannel(b);
    }
    live(false);
    // إذا توقف التطبيق فجأة وهو يرن: نمسح الإشعار ونرجع مستوى الصوت
    ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(RING);
    int sv = Web.prefs(this).getInt("vol", -1); if (sv >= 0) { oldVol = sv; restore(); }
    wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "baha:line"); wake.setReferenceCounted(false); wake.acquire();
    try { wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "baha:line"); wifi.setReferenceCounted(false); wifi.acquire(); } catch (Exception e) { }
    // الصفحة بعد ما تثبت الخدمة، عشان الجوالات البطيئة ما تقفل التطبيق
    H.postDelayed(new Runnable() { public void run() { if (me == null) return; try { Web.get(me); if (Web.act != null) Web.act.attach(); } catch (Exception e) { } } }, 300);
  }

  @Override public int onStartCommand(Intent i, int f, int id) {
    live(false);
    if (i != null && "no".equals(i.getAction())) { quiet(); Web.js("window.__nat&&__nat('no')"); }
    return START_STICKY;
  }

  @Override public void onDestroy() { quiet(); me = null; try { wake.release(); if (wifi != null) wifi.release(); } catch (Exception e) { } super.onDestroy(); }

  private Notification.Builder nb(String ch) { return (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this)).setSmallIcon(R.drawable.bell).setColor(0xFF4D281F); }
  private PendingIntent open(String act, int code) {
    return PendingIntent.getActivity(this, code, new Intent(this, MainActivity.class).putExtra("do", act).setAction(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  private void live(boolean mic) {
    Notification n = nb("live").setContentTitle("باها متصل").setContentText(mic ? "مكالمة جارية" : "توصلك الطلبات والمكالمات").setOngoing(true).setShowWhen(false).setContentIntent(open("show", 10)).build();
    try {
      if (Build.VERSION.SDK_INT >= 34) startForeground(LIVE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE | (mic ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0));
      else if (Build.VERSION.SDK_INT >= 30) startForeground(LIVE, n, mic ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST);
      else startForeground(LIVE, n);
    } catch (Exception e) { try { if (mic) live(false); } catch (Exception x) { } }
  }

  /** المكالمة تطلع من السماعة الخارجية وبصوت عالي. */
  private void speaker(boolean on) {
    try {
      AudioManager a = (AudioManager) getSystemService(AUDIO_SERVICE);
      a.setMode(on ? AudioManager.MODE_IN_COMMUNICATION : AudioManager.MODE_NORMAL);
      a.setSpeakerphoneOn(on);
      if (on) a.setStreamVolume(AudioManager.STREAM_VOICE_CALL, a.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0);
    } catch (Exception e) { }
  }

  private void loud(String kind, String title, String text, long ms) {
    boolean isCall = "call".equals(kind);
    Notification.Builder b = nb("ring").setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setOngoing(ms == 0).setAutoCancel(true)
      .setCategory(isCall ? Notification.CATEGORY_CALL : Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open("ring", 11)).setFullScreenIntent(open("ring", 11), true);
    if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MAX);
    if (isCall) {
      b.addAction(new Notification.Action.Builder(null, "🟢 رد", open("ans", 12)).build());
      b.addAction(new Notification.Action.Builder(null, "🔴 رفض", PendingIntent.getService(this, 13, new Intent(this, BellService.class).setAction("no"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
    }
    ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(RING, b.build());
    AudioManager a = (AudioManager) getSystemService(AUDIO_SERVICE);
    try { if (oldVol < 0) { oldVol = a.getStreamVolume(AudioManager.STREAM_ALARM); Web.prefs(this).edit().putInt("vol", oldVol).apply(); } a.setStreamVolume(AudioManager.STREAM_ALARM, a.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0); } catch (Exception e) { }
    AudioAttributes at = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    try {
      if (player != null) { player.release(); player = null; }
      player = MediaPlayer.create(this, isCall ? R.raw.call : "cmp".equals(kind) ? R.raw.siren : R.raw.bell, at, a.generateAudioSessionId());
      player.setLooping(true); player.setVolume(1, 1); player.start();
    } catch (Exception e) { }
    try {
      Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE); long[] p = isCall ? new long[]{0, 1000, 600} : new long[]{0, 500, 250, 500, 900};
      if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(p, 0), at); else v.vibrate(p, 0, at);
    } catch (Exception e) { }
    ringing = true; H.removeCallbacks(off); H.postDelayed(off, ms > 0 ? ms : MAX);
    if (Web.act != null) Web.act.lockScreen(true);
  }

  private void restore() {
    try { if (oldVol >= 0) ((AudioManager) getSystemService(AUDIO_SERVICE)).setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0); } catch (Exception e) { }
    oldVol = -1; Web.prefs(this).edit().remove("vol").apply();
  }
  private void quiet() {
    H.removeCallbacks(off); if (!ringing) return; ringing = false;
    try { if (player != null) { player.stop(); player.release(); } } catch (Exception e) { } player = null;
    try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).cancel(); } catch (Exception e) { }
    restore();
    ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(RING);
  }
}
