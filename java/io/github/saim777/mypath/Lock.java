package io.github.saim777.mypath;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The rules of the study lock, and what it remembers. The page sends how much of today is left. Nothing leaves this tablet. */
final class Lock {
    /** Apps for studying. The time in them counts as study time. */
    static final Set<String> STUDY = new HashSet<>(Arrays.asList("co.lazarus.nplal", "com.anthropic.claude", "com.samsung.android.app.notes"));
    /** Apps that a person may need at any moment. */
    private static final String[] NEEDED = {
        "com.android.settings", "com.android.phone", "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer", "com.samsung.android.incallui",
        "com.android.contacts", "com.google.android.contacts", "com.samsung.android.app.contacts", "com.google.android.apps.messaging", "com.samsung.android.messaging",
        "com.sec.android.app.clockpackage", "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.popupcalculator", "com.google.android.calculator",
        "com.sec.android.app.camera", "com.android.camera2", "com.google.android.GoogleCamera", "com.sec.android.gallery3d", "com.google.android.documentsui", "com.android.documentsui" };

    static SharedPreferences p(Context c) { return c.getSharedPreferences("lock", 0); }

    /** The study date. A new one starts at 5 in the morning, so a late evening still belongs to the same day. */
    private static Calendar date() { Calendar d = Calendar.getInstance(); d.add(Calendar.HOUR_OF_DAY, -5); return d; }
    static int today() { Calendar d = date(); return d.get(Calendar.YEAR) * 10000 + d.get(Calendar.MONTH) * 100 + 100 + d.get(Calendar.DAY_OF_MONTH); }

    /** Starts the counters again when a new day begins. */
    static void turn(Context c) {
        SharedPreferences p = p(c);
        int t = today();
        if (p.getInt("day", 0) == t) return;
        p.edit().putInt("day", t).putLong("study", 0).putInt("used", 0).putInt("waits", 0).putLong("until", 0)
            .putInt("base", p.getInt("ticked", 0)).putInt("baseN", p.getInt("n", 0)).apply();
    }

    static boolean rest(Context c) { return (p(c).getInt("rest", 0) >> (date().get(Calendar.DAY_OF_WEEK) - 1) & 1) == 1; }
    static boolean done(Context c) { return p(c).getInt("doneDay", 0) == today(); }
    static boolean off(Context c) { return p(c).getInt("offDay", 0) == today(); }
    static boolean free(Context c) { return System.currentTimeMillis() < p(c).getLong("until", 0); }
    /** Is there anything to guard today? */
    static boolean duty(Context c) { return p(c).getBoolean("on", false) && !rest(c) && !done(c) && !off(c) && usage(c); }
    static boolean closed(Context c) { return duty(c) && !free(c); }

    /** Has the page said today how much is left? */
    static boolean known(Context c) { return p(c).getInt("ruleDay", 0) == today(); }

    /** Minutes of tasks that were ticked today. */
    private static int ticked(SharedPreferences p) { return Math.max(0, p.getInt("ticked", 0) - (p.getInt("n", 0) == p.getInt("baseN", -1) ? p.getInt("base", 0) : 0)); }
    /** Minutes studied today: measured in the study apps, or the minutes of the finished tasks if that is more. */
    static int studied(Context c) { SharedPreferences p = p(c); return Math.max((int) (p.getLong("study", 0) / 60000), ticked(p)); }
    /** Break minutes that he has earned and not used yet. */
    static int earned(Context c) { SharedPreferences p = p(c); return Math.max(0, studied(c) * p.getInt("rate", 10) / 60 - p.getInt("used", 0)); }

    static void study(Context c, long ms) {
        p(c).edit().putLong("study", p(c).getLong("study", 0) + ms).apply();
        check(c);
    }
    /** The day is open when the chosen hours are reached. */
    private static void check(Context c) { int t = p(c).getInt("target", 0); if (t > 0 && studied(c) >= t) p(c).edit().putInt("doneDay", today()).apply(); }

    static void pause(Context c, int min, boolean fromEarned) {
        SharedPreferences p = p(c);
        SharedPreferences.Editor e = p.edit().putLong("until", System.currentTimeMillis() + min * 60000L);
        if (fromEarned) e.putInt("used", p.getInt("used", 0) + min); else e.putInt("waits", p.getInt("waits", 0) + 1);
        e.apply();
    }
    /** How long he waits before an app opens without a break: 15 seconds, and twice as long each time on the same day. */
    static int wait(Context c) { return Math.min(240, 15 << Math.min(4, p(c).getInt("waits", 0))); }

    /* ---------- From the page ---------- */
    static void set(Context c, String json) throws JSONException {
        JSONObject j = new JSONObject(json);
        turn(c);
        SharedPreferences.Editor e = p(c).edit().putInt("ruleDay", today());
        for (String k : new String[] { "left", "total", "ticked", "n", "rate", "target", "rest" }) if (j.has(k)) e.putInt(k, j.getInt(k));
        if (j.has("next")) e.putString("next", j.getString("next"));
        if (j.has("on")) { e.putBoolean("on", j.getBoolean("on")); e.putInt("offDay", 0); }
        if (j.optBoolean("offToday")) e.putInt("offDay", today());
        if (j.optBoolean("done")) e.putInt("doneDay", today());
        if (j.has("allow")) {
            Set<String> s = new HashSet<>();
            JSONArray a = j.getJSONArray("allow");
            for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
            e.putStringSet("allow", s);
        }
        e.apply();
        check(c);
    }

    static String get(Context c) {
        turn(c);
        SharedPreferences p = p(c);
        try {
            return new JSONObject().put("on", p.getBoolean("on", false)).put("usage", usage(c)).put("top", Settings.canDrawOverlays(c)).put("power", power(c))
                .put("closed", closed(c)).put("done", done(c)).put("off", off(c)).put("rest", rest(c)).put("study", studied(c)).put("earned", earned(c)).put("until", free(c) ? p.getLong("until", 0) : 0)
                .put("rate", p.getInt("rate", 10)).put("target", p.getInt("target", 0)).put("wait", wait(c)).put("allow", new JSONArray(p.getStringSet("allow", new HashSet<>()))).toString();
        } catch (JSONException e) { return "{}"; }
    }

    /* ---------- Which apps ---------- */
    private static Intent launcher() { return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER); }

    /** Apps that are never closed. */
    static Set<String> open(Context c) {
        Set<String> s = new HashSet<>(Arrays.asList(NEEDED));
        PackageManager pm = c.getPackageManager();
        s.add(c.getPackageName());
        s.addAll(STUDY);
        s.addAll(p(c).getStringSet("allow", new HashSet<>()));
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) s.add(r.activityInfo.packageName);
        for (Intent i : new Intent[] { new Intent(Intent.ACTION_DIAL), new Intent(MediaStore.ACTION_IMAGE_CAPTURE), new Intent(AlarmClock.ACTION_SHOW_ALARMS), new Intent(Settings.ACTION_SETTINGS) }) {
            ResolveInfo r = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (r != null) s.add(r.activityInfo.packageName);
        }
        String sms = Telephony.Sms.getDefaultSmsPackage(c);
        if (sms != null) s.add(sms);
        return s;
    }

    /** Apps that have an icon of their own. Only these are ever closed, so system windows such as questions, calls and keyboards always work. */
    static Set<String> withIcon(Context c) {
        Set<String> s = new HashSet<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(launcher(), 0)) s.add(r.activityInfo.packageName);
        return s;
    }

    static String apps(Context c) {
        PackageManager pm = c.getPackageManager();
        Set<String> own = p(c).getStringSet("allow", new HashSet<>()), open = open(c);
        TreeMap<String, JSONObject> all = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        try {
            for (ResolveInfo r : pm.queryIntentActivities(launcher(), 0)) {
                String id = r.activityInfo.packageName, name = r.activityInfo.applicationInfo.loadLabel(pm).toString();
                if (id.equals(c.getPackageName())) continue;
                all.put(name + " " + id, new JSONObject().put("id", id).put("name", name).put("on", open.contains(id)).put("fixed", open.contains(id) && !own.contains(id)));
            }
        } catch (JSONException e) { /* cannot happen */ }
        return new JSONArray(all.values()).toString();
    }

    static String name(Context c, String id) {
        try { PackageManager pm = c.getPackageManager(); return pm.getApplicationInfo(id, 0).loadLabel(pm).toString(); } catch (PackageManager.NameNotFoundException e) { return "This app"; }
    }

    /* ---------- What Android allows ---------- */
    static boolean usage(Context c) {
        AppOpsManager a = c.getSystemService(AppOpsManager.class);
        int m = Build.VERSION.SDK_INT >= 29 ? a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) : a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return m == AppOpsManager.MODE_ALLOWED;
    }
    static boolean power(Context c) { return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()); }

    /** The Android screen where he can allow it. */
    static Intent ask(Context c, String what) {
        Uri me = Uri.parse("package:" + c.getPackageName());
        switch (what) {
            case "usage": return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, me);
            case "usageAll": return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            case "top": return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me);
            case "power": return new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me);
            default: return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me);
        }
    }

    private Lock() { }
}
