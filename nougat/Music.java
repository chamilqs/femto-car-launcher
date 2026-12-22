package org.femto.crv;

import android.content.ContentUris;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.provider.MediaStore.Audio.Media;
import java.util.ArrayList;

final class Music {
    private final Home home;
    private final AudioManager audio;
    private final ArrayList<Long> ids = new ArrayList<>();
    private final ArrayList<String> titles = new ArrayList<>();
    private MediaPlayer player;
    private int index;
    private boolean ready;
    private final AudioManager.OnAudioFocusChangeListener focus = change -> {
        if (change < 0) pause();
    };

    Music(Home activity) {
        home = activity;
        audio = home.getSystemService(AudioManager.class);
    }

    void scan() {
        new Thread(() -> {
            ArrayList<Long> found = new ArrayList<>();
            ArrayList<String> labels = new ArrayList<>();
            try (Cursor c = home.getContentResolver().query(Media.EXTERNAL_CONTENT_URI,
                    new String[]{Media._ID, Media.TITLE}, Media.IS_MUSIC + "=1", null, Media.TITLE)) {
                while (c != null && c.moveToNext()) {
                    found.add(c.getLong(0));
                    labels.add(c.getString(1));
                }
            } catch (RuntimeException unavailable) {
                found.clear();
            }
            home.runOnUiThread(() -> {
                if (home.isDestroyed() || home.isFinishing()) return;
                if (found.isEmpty()) {
                    home.message("No hay música indexada en Android");
                    return;
                }
                new android.app.AlertDialog.Builder(home).setTitle("Música local")
                    .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                        ids.clear();
                        titles.clear();
                        ids.addAll(found);
                        titles.addAll(labels);
                        index = which;
                        select();
                    }).show();
            });
        }, "audio-library").start();
    }

    boolean local() { return player != null; }
    boolean playing() { return ready && player.isPlaying(); }
    int progress() {
        if (!ready || player.getDuration() <= 0) return 0;
        return (int) (1000L * player.getCurrentPosition() / player.getDuration());
    }

    String title() { return local() ? titles.get(index) : "Audio del sistema"; }

    void stop() {
        ready = false;
        if (player != null) {
            player.release();
            player = null;
            audio.abandonAudioFocus(focus);
        }
        home.updateMusic();
    }

    void pause() {
        if (playing()) player.pause();
        home.updateMusic();
    }

    private void failed() {
        stop();
        home.message("No se pudo reproducir la pista");
    }

    void control(int step) {
        if (step != 0) {
            index = Math.floorMod(index + step, ids.size());
            select();
        } else if (playing()) {
            pause();
            audio.abandonAudioFocus(focus);
        } else if (ready && audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            player.start();
            home.updateMusic();
        }
    }

    private void select() {
        stop();
        player = new MediaPlayer();
        player.setOnPreparedListener(p -> {
            if (player != p) return;
            ready = true;
            control(0);
        });
        player.setOnCompletionListener(p -> {
            if (player == p) control(1);
        });
        player.setOnErrorListener((p, what, extra) -> {
            if (player == p) failed();
            return true;
        });
        try {
            player.setDataSource(home, ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, ids.get(index)));
            player.prepareAsync();
            home.updateMusic();
        } catch (Exception e) {
            failed();
        }
    }
}
