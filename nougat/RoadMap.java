package org.femto.crv;

import android.content.Context;
import android.graphics.*;
import android.net.http.HttpResponseCache;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

final class RoadMap extends View {
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final LruCache<String, Bitmap> cache = new LruCache<>(40);
    private final Set<String> pending = new HashSet<>();
    private final Set<String> visible = Collections.synchronizedSet(new HashSet<>());
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final File directory;
    private double lat, lon;
    private int zoom;
    private boolean fixed, closed;
    private long retry;
    private final Runnable refresh = this::invalidate;

    private final Paint tiles = new Paint();

    RoadMap(Context context, boolean night) {
        super(context);
        directory = new File(context.getCacheDir(), "map");
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setColor(0xff162738);
        surface.setCornerRadius(16 * context.getResources().getDisplayMetrics().density);
        setBackground(surface);
        setClipToOutline(true);
        if (night) {
            // Invert the light basemap while keeping the position marker unchanged.
            tiles.setColorFilter(new ColorMatrixColorFilter(new float[]{
                -0.75f, 0, 0, 0, 205,
                0, -0.78f, 0, 0, 225,
                0, 0, -0.80f, 0, 246,
                0, 0, 0, 1, 0
            }));
        }
    }

    void center(double latitude, double longitude, int level) {
        lat = Math.max(-85.0511, Math.min(85.0511, latitude));
        lon = longitude;
        zoom = level;
        fixed = true;
        invalidate();
    }

    void clearFix() {
        fixed = false;
        visible.clear();
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        closed = true;
        visible.clear();
        pool.shutdownNow();
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    private static synchronized void installCache(File dir) throws IOException {
        if (HttpResponseCache.getInstalled() == null) HttpResponseCache.install(dir, 48L << 20);
    }

    private void load(String key) {
        if (closed || pending.size() >= 24 || SystemClock.elapsedRealtime() < retry || !pending.add(key)) return;
        pool.execute(() -> {
            if (!visible.contains(key)) {
                post(() -> { pending.remove(key); invalidate(); });
                return;
            }
            HttpURLConnection connection = null;
            Bitmap result = null;
            try {
                installCache(directory);
                connection = (HttpURLConnection) new URL("https://tile.openstreetmap.org/" + key + ".png").openConnection();
                connection.setRequestProperty("User-Agent", "FemtoCRV/0.2 (+https://github.com/chamilqs/femto-car-launcher)");
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(6000);
                try (InputStream input = connection.getInputStream()) {
                    result = BitmapFactory.decodeStream(input);
                }
            } catch (IOException e) {
                android.util.Log.w("RoadMap", e.getClass().getSimpleName());
            } finally {
                if (connection != null) connection.disconnect();
            }
            Bitmap tile = result;
            post(() -> {
                pending.remove(key);
                if (closed) return;
                if (tile != null) cache.put(key, tile);
                else {
                    retry = SystemClock.elapsedRealtime() + 30000;
                    removeCallbacks(refresh);
                    postDelayed(refresh, 30050);
                }
                invalidate();
            });
        });
    }

    @Override protected void onDraw(Canvas canvas) {
        int cx = getWidth()/2, cy = getHeight()/2;
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTextSize(18 * getResources().getDisplayMetrics().scaledDensity);
        pen.setColor(Color.WHITE);
        if (!fixed) {
            canvas.drawText("Esperando posición GPS", cx, cy, pen);
            return;
        }
        int n = 1 << zoom;
        double radians = Math.toRadians(lat);
        int x = (int) Math.round((lon + 180) / 360 * n * 256) - cx;
        int y = (int) Math.round((1 - Math.log(Math.tan(Math.PI/4 + radians/2)) / Math.PI) * n * 128) - cy;
        boolean drawn = false;
        Set<String> current = new HashSet<>();
        for (int i = Math.floorDiv(x, 256); i*256 < x + getWidth(); i++) {
            for (int j = Math.max(0, Math.floorDiv(y, 256)); j < n && j*256 < y + getHeight(); j++) {
                String key = zoom + "/" + Math.floorMod(i,n) + "/" + j;
                current.add(key);
                Bitmap tile = cache.get(key);
                if (tile == null) {
                    visible.add(key);
                    load(key);
                } else {
                    canvas.drawBitmap(tile, i*256-x, j*256-y, tiles);
                    drawn = true;
                }
            }
        }
        visible.retainAll(current);
        if (!drawn) {
            canvas.drawText(SystemClock.elapsedRealtime() < retry ? "Mapa no disponible · Reintentando" : "Cargando mapa…", cx, cy, pen);
            return;
        }
        float radius = 10 * getResources().getDisplayMetrics().density;
        canvas.drawCircle(cx, cy, radius * 1.45f, pen);
        pen.setColor(0xff006bed);
        canvas.drawCircle(cx, cy, radius, pen);
    }
}
