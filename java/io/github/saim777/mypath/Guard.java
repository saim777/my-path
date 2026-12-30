package io.github.saim777.mypath;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.text.format.DateFormat;
import android.widget.Toast;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Looks once a second which app is open, while the study lock has something to guard. If that app has to wait, the screen "Stop" comes in front of it. */
public class Guard extends Service {
    private static final int ID = 8;
    private static Guard here;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable round = this::look;
    /** Screens that are open now: "app/screen" and the app. Two can be open side by side. */
    private final Map<String, String> front = new LinkedHashMap<>();
    private final Map<String, Integer> leaving = new HashMap<>();
    private Set<String> open, icons;
    private long seen, last, listed, study;
    private int pushes;
    private boolean warned;
    private String shown = "";
    private BroadcastReceiver screen;

    /** Starts or stops the guard, as the rules say. */
    static void sync(Context c) {
        Intent i = new Intent(c, Guard.class);
        if (!Lock.p(c).getBoolean("on", false)) { c.stopService(i); return; }
        if (here != null) { here.open = null; here.again(0); return; }
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
        catch (RuntimeException e) { /* Android does not allow it right now. It starts when My path is opened. */ }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        here = this;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("lock", "Study lock", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        screen = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) keep(); again(0); }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen, f);
        seen = System.currentTimeMillis() - 3 * 3600000L;
        last = System.currentTimeMillis();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        shown = "";
        tell();
        again(0);
        return START_STICKY;
    }

    private void again(long ms) { clock.removeCallbacks(round); clock.postDelayed(round, ms); }

    private void look() {
        long now = System.currentTimeMillis();
        boolean awake = getSystemService(PowerManager.class).isInteractive();
        Lock.turn(this);
        if (Lock.duty(this) && awake) {
            events(now);
            if (open == null || now - listed > 60000) { open = Lock.open(this); icons = Lock.withIcon(this); listed = now; }
            String bad = null;
            boolean studying = false;
            for (Map.Entry<String, String> e : front.entrySet()) {
                String app = e.getValue();
                if (e.getKey().endsWith("/" + Stop.class.getName())) continue;
                if (Lock.STUDY.contains(app) || app.equals(getPackageName())) studying = true;
                else if (icons.contains(app) && !open.contains(app)) bad = app;
            }
            if (studying) study += Math.min(3000, now - last);
            if (study > 30000) keep();
            if (bad != null && !Lock.free(this)) cover(bad); else pushes = 0;
            long until = Lock.p(this).getLong("until", 0);
            if (bad != null && until - now < 60000 && until > now) { if (!warned) Toast.makeText(this, "Your break ends in a minute.", Toast.LENGTH_LONG).show(); warned = true; } else warned = false;
            last = now;
            tell();
            again(bad == null && Lock.free(this) ? 1500 : 700);
        } else {
            last = now;
            tell();
            if (awake) again(30000); // when the screen comes on, "screen" calls this again
        }
    }

    /** Study time is written down now and then, not each second. */
    private void keep() { long ms = study; study = 0; if (ms > 0) Lock.study(this, ms); }

    private void events(long now) {
        UsageEvents list = getSystemService(UsageStatsManager.class).queryEvents(seen, now + 1000);
        UsageEvents.Event e = new UsageEvents.Event();
        long newest = seen;
        while (list != null && list.hasNextEvent()) {
            list.getNextEvent(e);
            if (e.getTimeStamp() < seen) continue;
            newest = Math.max(newest, e.getTimeStamp() + 1);
            String k = e.getPackageName() + "/" + e.getClassName();
            switch (e.getEventType()) {
                case UsageEvents.Event.ACTIVITY_RESUMED: front.put(k, e.getPackageName()); break;
                case UsageEvents.Event.ACTIVITY_PAUSED: front.remove(k); leaving.merge(k, 1, Integer::sum); break;
                case UsageEvents.Event.ACTIVITY_STOPPED: // it follows each pause. Alone, it means that the app has crashed
                    if (leaving.getOrDefault(k, 0) > 0) leaving.merge(k, -1, Integer::sum); else front.remove(k);
                    break;
                case 26: case 27: front.clear(); leaving.clear(); break; // the tablet was turned off or on
                default: break;
            }
        }
        seen = newest;
    }

    private void cover(String app) {
        pushes++;
        if (pushes > 12) { front.values().removeIf(app::equals); pushes = 0; return; } // it is not really there
        if (pushes % 4 == 0) startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); // two apps side by side: close both
        if (pushes % 2 == 1) startActivity(new Intent(this, Stop.class).putExtra("app", app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    private void tell() {
        int left = Lock.p(this).getInt("left", 0);
        String t = !Lock.usage(this) ? "Study lock needs your permission again" : Lock.off(this) ? "Study lock is off for today" : Lock.done(this) ? "Today is done. All apps are open" : Lock.rest(this) ? "Free day. All apps are open"
            : Lock.free(this) ? "Break until " + DateFormat.getTimeFormat(this).format(new Date(Lock.p(this).getLong("until", 0))) : "Study lock is on" + (!Lock.known(this) ? "" : left == 1 ? ". 1 task left" : ". " + left + " tasks left");
        if (t.equals(shown)) return;
        shown = t;
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "lock") : new Notification.Builder(this);
        n.setSmallIcon(android.R.drawable.ic_lock_idle_lock).setContentTitle(t).setContentText("Tap to open your tasks").setOngoing(true).setShowWhen(false).setColor(getColor(R.color.deep))
            .setContentIntent(PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE));
        if (Build.VERSION.SDK_INT >= 31) n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(ID, n.build());
    }

    @Override
    public void onDestroy() {
        keep();
        here = null;
        clock.removeCallbacks(round);
        unregisterReceiver(screen);
        super.onDestroy();
    }

    /** After a restart of the tablet, or a new version of this app, the lock goes on by itself. */
    public static class Wake extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { sync(c); }
    }
}
