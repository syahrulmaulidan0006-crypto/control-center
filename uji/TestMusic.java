package com.example.controlcenter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;

/** Hanya untuk uji emulator: pemutar musik tiruan dengan sampul. */
public class TestMusic extends BroadcastReceiver {
    private static MediaSession session;

    @Override public void onReceive(Context context, Intent intent) {
        if (intent.hasExtra("timer")) {
            context.getSharedPreferences("cc", Context.MODE_MULTI_PROCESS).edit()
                    .putLong("timerEnd", System.currentTimeMillis()
                            + intent.getIntExtra("timer", 0) * 1000L).commit();
            return;
        }
        if (intent.hasExtra("setop")) {
            RecordService.stop();
            return;
        }
        if (intent.hasExtra("rekam")) {
            RecordActivity.open(context.getApplicationContext(), intent.getIntExtra("rekam", 0));
            return;
        }
        if (intent.hasExtra("ukuran")) {
            java.util.List<Item> all = Item.load(context);
            int[][] sizes = {{0, 1}, {3, 1}, {4, 2}, {7, 1}};
            for (int[] one : sizes) {
                Item.resize(context, all.get(one[0]), intent.getIntExtra("ukuran", 0) * one[1]);
            }
            return;
        }
        if (intent.hasExtra("daftar")) {
            // Meniru pengaturan tombol dari versi lama, tanpa hotspot.
            context.getSharedPreferences("cc", Context.MODE_MULTI_PROCESS).edit()
                    .putString("tiles", intent.getStringExtra("daftar"))
                    .remove("tilesSingle").commit();
            context.sendBroadcast(new Intent(OverlayService.REFRESH)
                    .setPackage(context.getPackageName()));
            return;
        }
        if (intent.hasExtra("henti")) {
            if (session != null) session.release();
            session = null;
            return;
        }
        if (intent.hasExtra("bening")) {
            context.getSharedPreferences("cc", Context.MODE_MULTI_PROCESS).edit()
                    .putInt("popupClear", intent.getIntExtra("bening", 50)).commit();
            return;
        }
        if (intent.hasExtra("gaya")) {
            context.getSharedPreferences("cc", Context.MODE_MULTI_PROCESS).edit()
                    .putInt("popupStyle", intent.getIntExtra("gaya", 0)).commit();
            return;
        }
        if (intent.hasExtra("atur")) {
            android.content.SharedPreferences.Editor e = context.getSharedPreferences("cc",
                    Context.MODE_MULTI_PROCESS).edit();
            if (intent.hasExtra("nyala")) {
                e.putBoolean(intent.getStringExtra("atur"),
                        intent.getBooleanExtra("nyala", false));
            } else {
                e.putInt(intent.getStringExtra("atur"), intent.getIntExtra("nilai", 0));
            }
            e.commit();
            context.sendBroadcast(new Intent(OverlayService.REFRESH)
                    .setPackage(context.getPackageName()));
            return;
        }
        if (intent.hasExtra("ikon")) {
            // Sejumlah notifikasi dengan ikon berbeda, untuk sisi kiri status bar.
            android.app.NotificationManager nm =
                    context.getSystemService(android.app.NotificationManager.class);
            nm.createNotificationChannel(new android.app.NotificationChannel("uji", "Uji",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT));
            int[] res = {R.drawable.ic_bell, R.drawable.ic_moon, R.drawable.ic_bluetooth,
                    R.drawable.ic_airplane, R.drawable.ic_hotspot};
            android.os.Bundle extra = new android.os.Bundle();
            extra.putBoolean("cc.tes", true);
            for (int i = 0; i < res.length; i++) {
                if (i >= intent.getIntExtra("ikon", 0)) {
                    nm.cancel(100 + i);
                    continue;
                }
                nm.notify(100 + i, new android.app.Notification.Builder(context, "uji")
                        .setSmallIcon(res[i]).setContentTitle("Ikon " + i)
                        .setContentText("Uji ikon").addExtras(extra)
                        .setGroup("g" + i).build());
            }
            return;
        }
        if (intent.hasExtra("notif")) {
            notice(context, intent.getIntExtra("notif", 0));
            return;
        }
        if (intent.hasExtra("balas")) {
            android.os.Bundle typed = android.app.RemoteInput.getResultsFromIntent(intent);
            android.util.Log.i("ControlCenter", "UJI balasan diterima: "
                    + (typed == null ? null : typed.getCharSequence("teks")));
            context.getSystemService(android.app.NotificationManager.class).cancel(7);
            return;
        }
        if (intent.hasExtra("baca")) {
            android.util.Log.i("ControlCenter", "UJI tandai dibaca");
            context.getSystemService(android.app.NotificationManager.class).cancel(7);
            return;
        }
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(art);
        c.drawColor(0xFFB5651D);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFE14D);
        c.drawCircle(150, 150, 90, p);
        String title = intent.getStringExtra("judul");
        String artist = intent.getStringExtra("penyanyi");
        if (session != null) session.release();
        session = new MediaSession(context.getApplicationContext(), "uji");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { state("putar", at, true); }
            @Override public void onPause() { state("jeda", at, false); }
            @Override public void onSeekTo(long to) { state("geser ke " + to, to, true); }
            @Override public void onSkipToNext() { state("berikutnya", 0, true); }
            @Override public void onSkipToPrevious() { state("sebelumnya", 0, true); }
        });
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE,
                        title == null ? "Lagu Uji" : title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,
                        artist == null ? "Artis Uji" : artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION,
                        intent.getIntExtra("panjang", 180) * 1000L)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build());
        state("mulai", intent.getIntExtra("posisi", 20) * 1000L, true);
        session.setActive(true);
    }

    private static long at;

    private static void state(String what, long position, boolean playing) {
        at = position;
        android.util.Log.i("ControlCenter", "UJI musik: " + what);
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        position, playing ? 1 : 0, android.os.SystemClock.elapsedRealtime())
                .build());
    }

    /** Notifikasi pesan dengan tombol balas dan tandai dibaca. */
    private static void notice(Context context, int number) {
        android.app.NotificationManager nm =
                context.getSystemService(android.app.NotificationManager.class);
        nm.createNotificationChannel(new android.app.NotificationChannel("uji", "Uji",
                android.app.NotificationManager.IMPORTANCE_DEFAULT));
        android.app.PendingIntent reply = android.app.PendingIntent.getBroadcast(context, 1,
                new Intent(context, TestMusic.class).putExtra("balas", 1),
                android.app.PendingIntent.FLAG_MUTABLE
                        | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
        android.app.PendingIntent read = android.app.PendingIntent.getBroadcast(context, 2,
                new Intent(context, TestMusic.class).putExtra("baca", 1),
                android.app.PendingIntent.FLAG_IMMUTABLE
                        | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
        android.graphics.drawable.Icon icon = android.graphics.drawable.Icon.createWithResource(
                context, R.drawable.ic_bell);
        android.os.Bundle extra = new android.os.Bundle();
        extra.putBoolean("cc.tes", true);
        nm.notify(7, new android.app.Notification.Builder(context, "uji")
                .setSmallIcon(R.drawable.ic_bell).setContentTitle("Rina")
                .setContentText("Sampai ketemu nanti sore " + number)
                .setCategory(android.app.Notification.CATEGORY_MESSAGE).addExtras(extra)
                .addAction(new android.app.Notification.Action.Builder(icon, "Balas", reply)
                        .addRemoteInput(new android.app.RemoteInput.Builder("teks").build())
                        .build())
                .addAction(new android.app.Notification.Action.Builder(icon, "Tandai dibaca",
                        read).setSemanticAction(
                        android.app.Notification.Action.SEMANTIC_ACTION_MARK_AS_READ).build())
                .build());
    }
}
