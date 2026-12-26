package com.tabaqbaha.jaras;
import android.content.*;
/** يرجع يشتغل لحاله بعد إعادة تشغيل الجوال أو تحديث التطبيق. */
public class BootReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) { String a = i == null ? "" : String.valueOf(i.getAction());
    if (a.equals(Intent.ACTION_BOOT_COMPLETED) || a.equals(Intent.ACTION_MY_PACKAGE_REPLACED) || a.endsWith("QUICKBOOT_POWERON")) BellService.start(c); }
}
