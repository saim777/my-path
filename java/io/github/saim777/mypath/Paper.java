package io.github.saim777.mypath;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows a question paper (PDF) inside the app, so no browser is needed. It is kept on the tablet for the next time. */
public class Paper extends Activity {
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LruCache<Integer, Bitmap> pages = new LruCache<>(6);
    private PdfRenderer pdf;
    private TextView note;
    private String url;

    static void open(Activity a, Uri u) { a.startActivity(new Intent(a, Paper.class).putExtra("url", u.toString())); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        url = getIntent().getStringExtra("url");
        note = new TextView(this);
        note.setTextColor(Color.WHITE); note.setTextSize(20); note.setGravity(Gravity.CENTER); note.setPadding(60, 60, 60, 60);
        note.setBackgroundColor(getColor(R.color.deep));
        note.setText("Opening the question paper");
        setContentView(note);
        work.execute(this::load);
    }

    private void load() {
        File f = new File(getCacheDir(), "paper-" + Integer.toHexString(url.hashCode()) + ".pdf");
        try {
            if (f.length() < 1000) {
                File part = new File(f.getPath() + ".part");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(20000); c.setReadTimeout(30000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MyPath");
                if (c.getResponseCode() != 200) throw new java.io.IOException("code " + c.getResponseCode());
                int all = c.getContentLength(), done = 0, n;
                byte[] buf = new byte[1 << 16];
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n); done += n;
                        String t = all > 0 ? "Opening the question paper\n" + Math.min(100, done * 100L / all) + "%" : "Opening the question paper";
                        ui.post(() -> note.setText(t));
                    }
                }
                if (!part.renameTo(f)) throw new java.io.IOException("space");
            }
            PdfRenderer r = new PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY));
            ui.post(() -> { if (isDestroyed()) r.close(); else { pdf = r; list(); } });
        } catch (Exception e) {
            f.delete();
            ui.post(() -> {
                note.setText("The paper did not open.\nTap here to try again.\n\nYou can also open it in your browser when the study lock is open.");
                note.setOnClickListener(v -> { note.setOnClickListener(null); note.setText("Opening the question paper"); work.execute(this::load); });
            });
        }
    }

    private void list() {
        int n = pdf.getPageCount();
        ListView l = new ListView(this);
        l.setDivider(null);
        l.setBackgroundColor(Color.parseColor("#3a4640"));
        l.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return n; }
            @Override public Object getItem(int i) { return i; }
            @Override public long getItemId(int i) { return i; }
            @Override public boolean isEnabled(int i) { return false; }
            @Override public View getView(int i, View old, ViewGroup all) {
                FrameLayout box = old instanceof FrameLayout ? (FrameLayout) old : new FrameLayout(Paper.this);
                box.removeAllViews();
                int w = Math.max(400, all.getWidth());
                ImageView v = new ImageView(Paper.this);
                v.setAdjustViewBounds(true);
                v.setContentDescription("Page " + (i + 1) + " of " + n);
                box.setPadding(0, 0, 0, 16);
                box.setTag(i);
                Bitmap have = pages.get(i);
                if (have != null && have.getWidth() >= Math.min(w, 2000) - 2) v.setImageBitmap(have);
                else { v.setMinimumHeight(w * 14 / 10); v.setBackgroundColor(Color.WHITE); work.execute(() -> page(i, Math.min(w, 2000), box, v)); }
                box.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return box;
            }
        });
        l.setFitsSystemWindows(true);
        setContentView(l);
    }

    private void page(int i, int w, View box, ImageView v) {
        try {
            if (pdf == null || !Integer.valueOf(i).equals(box.getTag())) return;
            PdfRenderer.Page p = pdf.openPage(i);
            Bitmap b = Bitmap.createBitmap(w, Math.max(1, w * p.getHeight() / Math.max(1, p.getWidth())), Bitmap.Config.ARGB_8888);
            b.eraseColor(Color.WHITE);
            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            p.close();
            ui.post(() -> { pages.put(i, b); if (Integer.valueOf(i).equals(box.getTag())) { v.setMinimumHeight(0); v.setImageBitmap(b); } });
        } catch (RuntimeException e) { /* a broken page stays white */ }
    }

    @Override
    protected void onDestroy() {
        work.execute(() -> { if (pdf != null) { pdf.close(); pdf = null; } });
        work.shutdown();
        super.onDestroy();
    }
}
