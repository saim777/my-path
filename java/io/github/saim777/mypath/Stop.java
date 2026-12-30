package io.github.saim777.mypath;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The screen in front of an app that has to wait. It always has a way through. */
public class Stop extends Activity {
    private static final int YELLOW = Color.parseColor("#ffcf33"), INK = Color.parseColor("#15180c"), PALE = Color.parseColor("#d9efe3");
    private final Handler clock = new Handler(Looper.getMainLooper());
    private String app = "";
    private int wait = -1;
    private Button need;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); app = String.valueOf(getIntent().getStringExtra("app")); draw(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); app = String.valueOf(i.getStringExtra("app")); wait = -1; clock.removeCallbacksAndMessages(null); draw(); }
    @Override protected void onResume() { super.onResume(); if (!Lock.closed(this)) go(app); }
    @Override protected void onPause() { super.onPause(); wait = -1; clock.removeCallbacksAndMessages(null); if (need != null) need.setText(R.string.need); }
    @Override public void onBackPressed() { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); }

    private int dp(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }
    private static String span(int min) { return min < 60 ? min + " min" : min / 60 + " h" + (min % 60 == 0 ? "" : " " + min % 60 + " min"); }

    private Typeface font(int id, Typeface other) {
        try { return Build.VERSION.SDK_INT >= 26 ? getResources().getFont(id) : other; } catch (RuntimeException e) { return other; }
    }

    private TextView text(LinearLayout box, String t, float size, int color, boolean bold, float gap) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(size); v.setTextColor(color); v.setGravity(Gravity.CENTER);
        v.setTypeface(font(bold ? R.font.khand : R.font.mukta, bold ? Typeface.create("sans-serif-condensed", Typeface.BOLD) : Typeface.DEFAULT));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(gap);
        box.addView(v, p);
        return v;
    }

    private Button button(LinearLayout box, String t, int fill, int color, int line, float gap, Runnable then) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(19); b.setAllCaps(false); b.setTextColor(color); b.setStateListAnimator(null);
        b.setTypeface(font(R.font.mukta_bold, Typeface.DEFAULT_BOLD));
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(14));
        if (line != 0) g.setStroke(dp(1.5f), line);
        b.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        p.topMargin = dp(gap);
        box.addView(b, p);
        b.setOnClickListener(v -> then.run());
        return b;
    }

    private void draw() {
        int left = Lock.p(this).getInt("left", 0), earned = Lock.earned(this);
        String next = Lock.p(this).getString("next", "");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(28), dp(16), dp(28), dp(40));
        text(box, Lock.name(this, app) + " waits", 46, Color.WHITE, true, 0);
        text(box, !Lock.known(this) ? "Open My path to see the tasks of today." : left == 0 ? "Open My path and tick what you have finished." : (left == 1 ? "1 task is left today." : left + " tasks are left today.") + (next.isEmpty() ? "" : "\nNext: " + next), 20, PALE, false, 10);
        text(box, "Studied today: " + span(Lock.studied(this)), 17, PALE, false, 8);
        button(box, "Open my tasks", YELLOW, INK, 0, 32, () -> { startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); });
        if (earned > 0) {
            int take = Math.min(10, earned);
            button(box, "Take a break, " + take + " min", Color.TRANSPARENT, Color.WHITE, Color.parseColor("#66ffffff"), 14, () -> { Lock.pause(this, take, true); go(app); });
            text(box, "You have earned " + span(earned) + ".", 16, PALE, false, 6);
        }
        need = button(box, getString(R.string.need), Color.TRANSPARENT, PALE, 0, 22, () -> { if (wait < 0) { wait = Lock.wait(this); count(); } });
        need.setTypeface(font(R.font.mukta, Typeface.DEFAULT));
        text(box, "It opens for 5 minutes after a short wait.", 15, PALE, false, 0);

        // The hills of the page "Today", then the words.
        DisplayMetrics m = getResources().getDisplayMetrics();
        ImageView hills = new ImageView(this);
        hills.setImageResource(R.drawable.hills);
        hills.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        mid.addView(hills, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(m.heightPixels * 28 / 100, m.widthPixels * 21 / 120)));
        mid.addView(box, new LinearLayout.LayoutParams(Math.min(m.widthPixels, dp(520)), ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView all = new ScrollView(this);
        all.setFillViewport(true);
        all.setBackgroundColor(getColor(R.color.deep));
        all.addView(mid);
        boolean day = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        if (Build.VERSION.SDK_INT >= 35 && day) all.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR); // from Android 15 the sky is behind the status bar
        setContentView(all);
    }

    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); wait = -1; clock.removeCallbacksAndMessages(null); draw(); }

    private void count() {
        if (wait <= 0) { Lock.pause(this, 5, false); go(app); return; }
        need.setText("Opens in " + (wait < 60 ? wait + " s" : wait / 60 + " min " + wait % 60 + " s"));
        wait--;
        clock.postDelayed(this::count, 1000);
    }

    /** Opens the app that was waiting. */
    private void go(String id) {
        Intent i = getPackageManager().getLaunchIntentForPackage(id);
        if (i != null) startActivity(i);
        Guard.sync(this);
        finish();
    }
}
