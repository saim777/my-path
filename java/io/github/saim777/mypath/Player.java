package io.github.saim777.mypath;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** While the page plays sound, this keeps the app awake with the screen off, and shows play buttons on the lock screen. */
public class Player extends Service {
    private static final int ID = 7;
    private static boolean running;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tired = this::stopSelf;
    private MediaSession session;

    static void state(Context c, int state, String title) {
        Intent i = new Intent(c, Player.class).putExtra("state", state).putExtra("title", title);
        if (state == 0) { if (running) c.stopService(i); return; }
        if (state == 2 && !running) return;
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
        catch (RuntimeException e) { /* Android does not allow it right now. The sound goes on while the page is open. */ }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("listen", "Listening", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        session = new MediaSession(this, "My path");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { page("play"); }
            @Override public void onPause() { page("pause"); }
            @Override public void onSkipToNext() { page("next"); }
            @Override public void onSkipToPrevious() { page("prev"); }
            @Override public void onStop() { page("pause"); }
        });
        session.setActive(true);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null) { stopSelf(); return START_NOT_STICKY; }
        if (i.getAction() != null) { page(i.getAction()); return START_NOT_STICKY; }
        boolean on = i.getIntExtra("state", 1) == 1;
        String title = i.getStringExtra("title");
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, "My path").build());
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP)
            .setState(on ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build());
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "listen") : new Notification.Builder(this);
        n.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText("My path").setOngoing(on).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setColor(getColor(R.color.deep))
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
            .addAction(button(android.R.drawable.ic_media_previous, "Back", "prev"))
            .addAction(on ? button(android.R.drawable.ic_media_pause, "Pause", "pause") : button(android.R.drawable.ic_media_play, "Play", "play"))
            .addAction(button(android.R.drawable.ic_media_next, "Next", "next"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (Build.VERSION.SDK_INT >= 31) n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(ID, n.build());
        clock.removeCallbacks(tired);
        if (!on) clock.postDelayed(tired, 10 * 60000L);
        return START_NOT_STICKY;
    }

    private Notification.Action button(int icon, String name, String what) {
        Intent i = new Intent(this, Player.class).setAction(what);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), name, PendingIntent.getService(this, what.hashCode(), i, PendingIntent.FLAG_IMMUTABLE)).build();
    }

    private void page(String what) {
        MainActivity a = MainActivity.here;
        if (a == null) stopSelf(); else a.js("window.appButton&&appButton('" + what + "')");
    }

    @Override
    public void onDestroy() {
        running = false;
        clock.removeCallbacks(tired);
        session.release();
        super.onDestroy();
    }
}
