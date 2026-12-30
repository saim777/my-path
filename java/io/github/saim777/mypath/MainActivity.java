package io.github.saim777.mypath;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsPromptResult;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.UUID;
import org.json.JSONException;

/** Shows one web page in full screen, and gives it what a browser cannot do: open another app, take photos, show question papers,
    keep sound playing with the screen off, and the study lock. */
public class MainActivity extends Activity {
    static final String ORIGIN = "https://saim777.github.io", PATH = "/my-path/", HOME = ORIGIN + PATH;
    static final String OTHER = "co.lazarus.nplal", CLAUDE = "com.anthropic.claude";
    static final boolean TEST = false;
    static final int PICK = 1;
    static MainActivity here;

    private WebView web;
    private View above, below;
    /** Only our own page gets this word. A page inside it, such as a video player, cannot use the app without it. */
    private final String word = UUID.randomUUID().toString();
    private ValueCallback<Uri[]> waiting;
    private Uri shot;
    private View video;
    private WebChromeClient.CustomViewCallback videoEnd;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        here = this;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        above = new View(this);
        below = new View(this);
        web = new WebView(this);
        int full = ViewGroup.LayoutParams.MATCH_PARENT;
        box.addView(above, new LinearLayout.LayoutParams(full, 0));
        box.addView(web, new LinearLayout.LayoutParams(full, 0, 1));
        box.addView(below, new LinearLayout.LayoutParams(full, 0));
        paint();
        setContentView(box);
        // From Android 15 an app draws behind the status bar and the navigation bar. Keep the page between them.
        if (Build.VERSION.SDK_INT >= 35) box.setOnApplyWindowInsetsListener((v, all) -> {
            Insets bars = all.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int keys = all.getInsets(WindowInsets.Type.ime()).bottom;
            v.setPadding(bars.left, 0, bars.right, 0);
            tall(above, bars.top);
            tall(below, Math.max(bars.bottom, keys));
            return WindowInsets.CONSUMED;
        });

        if (TEST) WebView.setWebContentsDebuggingEnabled(true);
        web.setBackgroundColor(getColor(R.color.deep));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " MyPathApp/" + BuildInfo.CODE);
        web.setWebViewClient(new Pages());
        web.setWebChromeClient(new Files());
        web.addJavascriptInterface(new Bridge(), "MyPathApp");
        if (saved == null || web.restoreState(saved) == null) open(getIntent());
        Guard.sync(this);
    }

    private static void tall(View v, int px) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p.height != px) { p.height = px; v.setLayoutParams(p); }
    }

    private void paint() {
        above.setBackgroundColor(getColor(R.color.deep));
        below.setBackgroundColor(getColor(R.color.paper));
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        paint();
    }

    /* ---------- Which page ---------- */
    private static boolean mine(Uri u) {
        return u != null && u.toString().startsWith(ORIGIN + "/") && u.getPath() != null && (u.getPath() + "/").startsWith(PATH);
    }

    private void open(Intent i) {
        Uri u = i == null ? null : i.getData();
        web.loadUrl(mine(u) ? u.toString() : HOME);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i != null && mine(i.getData())) web.loadUrl(i.getData().toString());
    }

    @Override
    public void onBackPressed() {
        if (video != null) videoEnd.onCustomViewHidden();
        else if (web.canGoBack()) web.goBack(); else moveTaskToBack(true);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        Player.state(this, 0, "");
        if (here == this) here = null;
        ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        super.onDestroy();
    }

    void js(String code) { runOnUiThread(() -> web.evaluateJavascript(code, null)); }

    private boolean go(Intent i) {
        try { startActivity(i); return true; } catch (ActivityNotFoundException | SecurityException e) { return false; }
    }

    class Pages extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            if (mine(u) && !u.getPath().endsWith(".apk")) return false;
            if (!r.isForMainFrame()) return false;
            String way = u.getScheme(), path = String.valueOf(u.getPath()).toLowerCase();
            if ("https".equals(way) && path.endsWith(".pdf")) Paper.open(MainActivity.this, u);
            else if ("https".equals(way) || "http".equals(way) || "mailto".equals(way) || "tel".equals(way)) go(new Intent(Intent.ACTION_VIEW, u));
            return true;
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) v.loadDataWithBaseURL(null, "<!DOCTYPE html><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<body style='margin:0;min-height:100vh;display:grid;place-items:center;background:#075235;color:#fff;font:20px/1.5 sans-serif;text-align:center'>"
                + "<div style='padding:24px'><h1 style='font-size:32px;margin:0 0 8px'>No internet</h1><p style='margin:0 0 24px'>The first start needs internet. After that it also works offline.</p>"
                + "<a href='" + HOME + "' style='display:inline-block;background:#ffcf33;color:#15180c;text-decoration:none;font-weight:700;border-radius:12px;padding:14px 30px'>Try again</a></div>", "text/html", "utf-8", null);
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
    }

    /* ---------- Photos, and videos in full screen ---------- */
    class Files extends WebChromeClient {
        /** Without this, Android shows a grey picture before a video begins. */
        @Override
        public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }

        /** The page asks for the word with prompt("my-path"). Here the address of the asking page is known. */
        @Override
        public boolean onJsPrompt(WebView v, String url, String text, String old, JsPromptResult r) {
            if (!"my-path".equals(text)) return false;
            if (mine(Uri.parse(url))) r.confirm(word); else r.cancel();
            return true;
        }

        @Override
        public void onShowCustomView(View v, CustomViewCallback end) {
            if (video != null) { end.onCustomViewHidden(); return; }
            video = v;
            videoEnd = end;
            v.setBackgroundColor(0xff000000);
            ((ViewGroup) getWindow().getDecorView()).addView(v, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            bars(false);
        }

        @Override
        public void onHideCustomView() {
            if (video == null) return;
            ((ViewGroup) getWindow().getDecorView()).removeView(video);
            video = null;
            videoEnd = null;
            bars(true);
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> answer, FileChooserParams p) {
            if (waiting != null) waiting.onReceiveValue(null);
            waiting = answer;
            shot = Shots.fresh(MainActivity.this);
            Intent photo = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, shot)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            photo.setClipData(ClipData.newRawUri("", shot));
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
            Intent first = p.isCaptureEnabled() ? photo : pick, second = p.isCaptureEnabled() ? pick : photo;
            if (start(first) || start(second)) return true;
            waiting = null;
            Toast.makeText(MainActivity.this, "No camera or photo app found.", Toast.LENGTH_LONG).show();
            return false;
        }

        private boolean start(Intent i) {
            try { startActivityForResult(i, PICK); return true; } catch (ActivityNotFoundException | SecurityException e) { return false; }
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || waiting == null) return;
        Uri[] got = null;
        if (result == RESULT_OK) {
            ClipData many = data == null ? null : data.getClipData();
            if (shot != null && Shots.file(this, shot).length() > 0) got = new Uri[] { shot };
            else if (many != null && many.getItemCount() > 0) {
                got = new Uri[many.getItemCount()];
                for (int i = 0; i < got.length; i++) got[i] = many.getItemAt(i).getUri();
            } else if (data != null && data.getData() != null) got = new Uri[] { data.getData() };
        }
        waiting.onReceiveValue(got);
        waiting = null;
    }

    /** From Android 13 the play buttons and the note of the study lock show only if he allows it. Asks once. */
    private void notes() {
        String what = "android.permission.POST_NOTIFICATIONS";
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(what) == PackageManager.PERMISSION_GRANTED || Lock.p(this).getBoolean("asked", false)) return;
        Lock.p(this).edit().putBoolean("asked", true).apply();
        requestPermissions(new String[] { what }, 5);
    }

    private void bars(boolean show) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (show) c.show(WindowInsets.Type.systemBars()); else c.hide(WindowInsets.Type.systemBars());
        } else getWindow().getDecorView().setSystemUiVisibility(show ? 0 : View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        if (show) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /* ---------- What the page can ask for ---------- */
    class Bridge {
        @JavascriptInterface
        public int version(String k) { if (!word.equals(k)) return 0; return BuildInfo.CODE; }

        /** Does the other app take this link? */
        @JavascriptInterface
        public boolean takes(String k, String url) { if (!word.equals(k)) return false; return link(url).resolveActivity(getPackageManager()) != null; }

        /** Opens the other app: at the link if it takes it ("link"), else on its first screen ("app"). "none" means that it is not installed. */
        @JavascriptInterface
        public String openOther(String k, String url, String hint, boolean beside) { if (!word.equals(k)) return "";
            PackageManager pm = getPackageManager();
            Intent i = url == null || url.isEmpty() ? null : link(url);
            String how = "link";
            if (i == null || i.resolveActivity(pm) == null) { i = pm.getLaunchIntentForPackage(OTHER); how = "app"; }
            if (i == null) return "none";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (beside) i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
            final Intent go = i;
            runOnUiThread(() -> {
                if (hint != null && !hint.isEmpty()) Toast.makeText(MainActivity.this, hint, Toast.LENGTH_LONG).show();
                if (go(go)) return;
                Intent plain = pm.getLaunchIntentForPackage(OTHER);
                if (plain != null) go(plain);
            });
            return how;
        }

        /** The links that the other app says it takes, read from its own description on this tablet. */
        @JavascriptInterface
        public String otherLinks(String k) { if (!word.equals(k)) return ""; return Links.read(MainActivity.this, OTHER); }

        /** Opens the Claude app. False means that it is not installed. */
        @JavascriptInterface
        public boolean openClaude(String k) { if (!word.equals(k)) return false;
            Intent i = getPackageManager().getLaunchIntentForPackage(CLAUDE);
            if (i != null) runOnUiThread(() -> go(i));
            return i != null;
        }

        /* The study lock. Lock.java has the rules. */
        @JavascriptInterface
        public String lock(String k) { if (!word.equals(k)) return ""; return Lock.get(MainActivity.this); }

        @JavascriptInterface
        public boolean lockSet(String k, String json) { if (!word.equals(k)) return false;
            boolean was = Lock.p(MainActivity.this).getBoolean("on", false);
            try { Lock.set(MainActivity.this, json); } catch (JSONException e) { return false; }
            runOnUiThread(() -> {
                if (!was && Lock.p(MainActivity.this).getBoolean("on", false)) notes();
                Guard.sync(MainActivity.this);
            });
            return true;
        }

        /** A break that he has earned. */
        @JavascriptInterface
        public boolean lockBreak(String k, int min) { if (!word.equals(k)) return false;
            if (min < 1 || min > Lock.earned(MainActivity.this)) return false;
            Lock.pause(MainActivity.this, min, true);
            runOnUiThread(() -> Guard.sync(MainActivity.this));
            return true;
        }

        /** Opens the Android screen where he can allow something: "usage", "top", "power" or "info". */
        @JavascriptInterface
        public void lockAsk(String k, String what) { if (!word.equals(k)) return; runOnUiThread(() -> { if (!go(Lock.ask(MainActivity.this, what)) && "usage".equals(what)) go(Lock.ask(MainActivity.this, "usageAll")); }); }

        @JavascriptInterface
        public String apps(String k) { if (!word.equals(k)) return ""; return Lock.apps(MainActivity.this); }

        /** 1 = the page is playing sound, 2 = paused, 0 = stopped. */
        @JavascriptInterface
        public void sound(String k, int state, String title) { if (!word.equals(k)) return; runOnUiThread(() -> { if (state == 1) notes(); Player.state(MainActivity.this, state, title); }); }

        private Intent link(String url) { return new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(OTHER); }
    }
}
