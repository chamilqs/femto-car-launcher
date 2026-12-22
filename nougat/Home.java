package org.femto.crv;

import android.app.Activity;
import android.Manifest;
import android.location.*;
import android.os.Handler;
import android.os.SystemClock;
import android.content.SharedPreferences;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Home extends Activity implements LocationListener {
    private static final String[] DEFAULTS = {
        "com.google.android.apps.maps", "com.nwd.radio",
        "com.nwd.android.music.ui", "com.nwd.bt.music"
    };
    private static final String[] TITLES = {"Mapas", "Radio", "Música", "Bluetooth"};
    private int accent;
    private SharedPreferences prefs;
    private LocationManager gps;
    private Music music;
    private RoadMap map;
    private TextView speed, status, track, play, source;
    private ProgressBar progress;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (started && !browsing && music.local()) {
                progress.setProgress(music.progress());
                if (music.playing()) handler.postDelayed(this, 1000);
            }
        }
    };
    private Location fix;
    private boolean started;
    private final Handler handler = new Handler();
    private final Runnable stale = () -> resetFix("Sin señal");
    private boolean browsing;
    private PackageManager pm;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pm = getPackageManager();
        prefs = getPreferences(0);
        gps = getSystemService(LocationManager.class);
        music = new Music(this);
        dashboard();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        dashboard();
    }

    @Override public void onBackPressed() {
        if (browsing) dashboard();
        else if (!getIntent().hasCategory(Intent.CATEGORY_HOME)) super.onBackPressed();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout page() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xff091521);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int inset = dp(16);
        content.setPadding(inset, inset, inset, inset);
        scroll.addView(content);
        setContentView(scroll);
        return content;
    }

    private TextView tile(LinearLayout row, String title, View.OnClickListener action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setPadding(dp(3), 0, dp(3), 0);
        button.setText(title);
        button.setTextSize(17);
        button.setTextColor(0xfff2f8ff);
        button.setMaxLines(2);
        button.setMinimumHeight(dp(64));
        button.setOnClickListener(action);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xff182e40);
        shape.setCornerRadius(dp(16));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x5548e4b4), shape, null));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -1, 1);
        size.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(button, size);
        return button;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout line = new LinearLayout(this);
        parent.addView(line, -1, -2);
        return line;
    }

    private void shortcuts(LinearLayout content) {
        LinearLayout line = null;
        int count = getResources().getConfiguration().screenWidthDp >= 720 ? 6 : 2;
        for (int i = 0; i < DEFAULTS.length; i++) {
            if (i % count == 0) line = row(content);
            final int slot = i;
            String saved = getPreferences(0).getString("slot" + i, null);
            Intent target = saved == null ? pm.getLaunchIntentForPackage(DEFAULTS[i])
                : Intent.makeMainActivity(ComponentName.unflattenFromString(saved));
            ResolveInfo info = target == null ? null : pm.resolveActivity(target, 0);
            String label = saved == null ? TITLES[i] : info == null ? "Elegir app" : info.loadLabel(pm).toString();
            TextView access = tile(line, label, v -> {
                if (info == null || !open(target)) apps(slot);
            });
            access.setOnLongClickListener(v -> {
                apps(slot);
                return true;
            });
        }
        if (count == 2) line = row(content);
        tile(line, "Apps", v -> apps(-1)).setTextColor(accent);
        tile(line, "Ajustes", v -> options()).setTextColor(accent);
    }

    private void media(int key) {
        AudioManager audio = getSystemService(AudioManager.class);
        if (audio == null) return;
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    private boolean open(Intent intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK |
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this, "No se puede abrir esta aplicación", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void apps(int slot) {
        leavePanel();
        LinearLayout content = page();
        tile(row(content), slot < 0 ? "‹  Inicio" : "‹  Cancelar cambio de " + TITLES[slot],
            v -> dashboard()).setTextColor(accent);
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> entries = new ArrayList<>(pm.queryIntentActivities(query, 0));
        Collections.sort(entries, new ResolveInfo.DisplayNameComparator(pm));
        int columns = Math.max(1, getResources().getConfiguration().screenWidthDp / 220);
        LinearLayout line = null;
        int index = 0;
        for (ResolveInfo app : entries) {
            if (getPackageName().equals(app.activityInfo.packageName) || !app.activityInfo.exported) continue;
            if (index++ % columns == 0) line = row(content);
            ComponentName component = new ComponentName(app.activityInfo.packageName, app.activityInfo.name);
            tile(line, app.loadLabel(pm).toString(), v -> {
                if (slot < 0) {
                    open(Intent.makeMainActivity(component));
                } else {
                    getPreferences(0).edit().putString("slot" + slot, component.flattenToString()).apply();
                    dashboard();
                }
            });
        }
    }
    private TextView label(LinearLayout parent, String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine();
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
        parent.addView(view, -1, -2);
        return view;
    }

    private void dashboard() {
        browsing = false;
        accent = prefs.getInt("color", 0xff48e4b4);
        LinearLayout content = page();
        boolean wide = getResources().getConfiguration().screenWidthDp >= 720;
        LinearLayout header = row(content);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("HH:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(34);
        clock.setTextColor(accent);
        header.addView(clock, new LinearLayout.LayoutParams(0, -2, 1));
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE, d MMM");
        date.setFormat24Hour("EEE, d MMM");
        date.setTextSize(18);
        date.setTextColor(0xffbdd0df);
        header.addView(date);
        if (wide) {
            TextView brand = label(header, "F E M T O    /    CR-V", 16, 0xffbdd0df);
            brand.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            brand.setGravity(Gravity.END);
        }
        LinearLayout body = row(content);
        if (!wide) body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        int height = Math.max(400, getResources().getConfiguration().screenHeightDp - 160);
        body.addView(left, wide ? new LinearLayout.LayoutParams(0, dp(height), 0.4f)
            : new LinearLayout.LayoutParams(-1, -2));
        speed = label(left, "—", 76, accent);
        label(left, prefs.getBoolean("miles", false) ? "mph" : "km/h", 19, 0xffbdd0df);
        status = tile(row(left), "Activar GPS", v -> enableGps());
        track = label(left, "", 18, 0xfff2f8ff);
        track.setPadding(0, dp(10), 0, dp(6));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        progress.setMax(1000);
        left.addView(progress, -1, dp(5));
        LinearLayout controls = row(left);
        tile(controls, "Anterior", v -> transport(-1));
        play = tile(controls, "", v -> transport(0));
        play.setTextColor(accent);
        tile(controls, "Siguiente", v -> transport(1));
        source = tile(row(left), "", v -> {
            if (music.local()) music.stop();
            else if (allowed(Manifest.permission.READ_EXTERNAL_STORAGE)) music.scan();
            else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 2);
        });
        updateMusic();

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(6), dp(4), dp(4), dp(4));
        body.addView(right, wide ? new LinearLayout.LayoutParams(0, dp(height), 0.6f)
            : new LinearLayout.LayoutParams(-1, dp(360)));
        map = null;
        if (prefs.getBoolean("online", false)) {
            map = new RoadMap(this, prefs.getBoolean("night", false));
            right.addView(map, new LinearLayout.LayoutParams(-1, 0, 1));
            LinearLayout tools = row(right);
            tile(tools, "−", v -> zoom(-1)).setTextSize(26);
            TextView credit = tile(tools, "© OpenStreetMap contributors", v ->
                open(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.openstreetmap.org/copyright"))));
            ((LinearLayout.LayoutParams)credit.getLayoutParams()).weight = 3;
            credit.setTextSize(16);
            tile(tools, "+", v -> zoom(1)).setTextSize(26);
        } else {
            right.setGravity(Gravity.CENTER);
            right.setBackgroundColor(0xff102233);
            label(right, "Mapa en línea", 26, accent);
            TextView notice = label(right, "OpenStreetMap recibirá tu IP y las zonas visibles del mapa.", 17, 0xffbdd0df);
            notice.setSingleLine(false);
            notice.setPadding(dp(24), dp(16), dp(24), dp(16));
            tile(row(right), "Activar mapa", v -> {
                prefs.edit().putBoolean("online", true).apply();
                dashboard();
                if (!prefs.getBoolean("gps", false)) enableGps();
            });
        }
        shortcuts(content);
        watch();
    }

    private void zoom(int step) {
        int level = Math.max(3, Math.min(18, prefs.getInt("zoom", 15) + step));
        prefs.edit().putInt("zoom", level).apply();
        if (fix != null) map.center(fix.getLatitude(), fix.getLongitude(), level);
    }

    void updateMusic() {
        handler.removeCallbacks(tick);
        progress.setVisibility(music.local() ? View.VISIBLE : View.GONE);
        tick.run();
        track.setText(music.title());
        play.setText(music.local() ? (music.playing() ? "Pausa" : "Reproducir") : "Play / Pausa");
        source.setText(music.local() ? "Volver al audio del sistema" : "Elegir música local");
    }

    void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void transport(int step) {
        if (music.local()) music.control(step);
        else media(step == 0 ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE :
            step < 0 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : KeyEvent.KEYCODE_MEDIA_NEXT);
    }

    private void leavePanel() {
        browsing = true;
        handler.removeCallbacks(tick);
        unwatch();
    }

    private void options() {
        leavePanel();
        LinearLayout content = page();
        tile(row(content), "‹  Volver al tablero", v -> dashboard()).setTextColor(accent);
        label(content, "Color de acento", 18, 0xffbdd0df);
        LinearLayout colors = row(content);
        int[] palette = {0xff48e4b4, 0xff79caff, 0xffffbf62};
        String[] names = {"Menta", "Azul", "Ámbar"};
        for (int i = 0; i < palette.length; i++) {
            int color = palette[i];
            tile(colors, names[i], v -> {
                prefs.edit().putInt("color", color).apply();
                dashboard();
            }).setTextColor(color);
        }
        boolean miles = prefs.getBoolean("miles", false);
        tile(row(content), miles ? "Cambiar a km/h" : "Cambiar a mph", v -> {
            prefs.edit().putBoolean("miles", !miles).apply();
            dashboard();
        });
        if (prefs.getBoolean("online", false)) tile(row(content), "Desactivar mapa en línea", v -> {
            prefs.edit().putBoolean("online", false).apply();
            dashboard();
        });
        if (prefs.getBoolean("gps", false)) tile(row(content), "Desactivar GPS en Femto", v -> {
            prefs.edit().putBoolean("gps", false).apply();
            dashboard();
        });
        boolean night = prefs.getBoolean("night", false);
        tile(row(content), night ? "Mapa diurno" : "Mapa nocturno", v -> {
            prefs.edit().putBoolean("night", !night).apply();
            dashboard();
        });
        tile(row(content), "Restaurar los cuatro accesos originales", v -> {
            SharedPreferences.Editor edit = prefs.edit();
            for (int i = 0; i < DEFAULTS.length; i++) edit.remove("slot" + i);
            edit.apply();
            dashboard();
        });
        tile(row(content), "Ajustes de Android", v -> open(new Intent(Settings.ACTION_SETTINGS)));
        TextView tip = label(content, "Mantén pulsado un acceso del tablero para cambiarlo.", 16, 0xffbdd0df);
        tip.setSingleLine(false);
    }

    private boolean allowed(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void enableGps() {
        if (!allowed(Manifest.permission.ACCESS_FINE_LOCATION)) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
        } else {
            prefs.edit().putBoolean("gps", true).apply();
            watch();
            if (gps != null && gps.getAllProviders().contains(LocationManager.GPS_PROVIDER)
                    && !gps.isProviderEnabled(LocationManager.GPS_PROVIDER))
                open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        if (grants.length == 0 || grants[0] != PackageManager.PERMISSION_GRANTED) {
            message("Permiso denegado. Puedes activarlo en Ajustes de Android.");
            return;
        }
        if (code == 1) enableGps();
        if (code == 2) music.scan();
    }

    private void watch() {
        if (!started || browsing) return;
        if (!prefs.getBoolean("gps", false) || !allowed(Manifest.permission.ACCESS_FINE_LOCATION)) {
            resetFix("Activar GPS");
            return;
        }
        try {
            if (gps == null || gps.getProvider(LocationManager.GPS_PROVIDER) == null) {
                resetFix("GPS no disponible");
                return;
            }
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
            if (!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) resetFix("Encender GPS en Android");
            else if (fix == null) resetFix("Buscando GPS…");
            else onLocationChanged(fix);
        } catch (SecurityException | IllegalArgumentException e) {
            resetFix("GPS no disponible");
        }
    }

    private void unwatch() {
        if (gps != null) {
            try { gps.removeUpdates(this); } catch (SecurityException ignored) {}
        }
        resetFix("Activar GPS");
    }

    private void resetFix(String text) {
        handler.removeCallbacks(stale);
        fix = null;
        speed.setText("—");
        status.setText(text);
        if (map != null) map.clearFix();
    }

    @Override public void onLocationChanged(Location location) {
        if (!started || browsing || !prefs.getBoolean("gps", false)) return;
        long age = (SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos()) / 1000000;
        if (!Speed.usable(age, location.getAccuracy())) {
            resetFix("Señal débil");
            return;
        }
        fix = location;
        handler.removeCallbacks(stale);
        handler.postDelayed(stale, Speed.TIMEOUT_MS - Math.max(0, age));
        speed.setText(location.hasSpeed() ? Speed.format(location.getSpeed(), prefs.getBoolean("miles", false)) : "—");
        status.setText(location.hasAccuracy() ? "GPS   ·   ±" + Math.round(location.getAccuracy()) + " m" : "GPS activo");
        if (map != null) map.center(location.getLatitude(), location.getLongitude(), prefs.getInt("zoom", 15));
    }

    @Override public void onProviderDisabled(String provider) { resetFix("Encender GPS en Android"); }
    @Override public void onProviderEnabled(String provider) { resetFix("Buscando GPS…"); }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    @Override protected void onStart() {
        super.onStart();
        started = true;
        updateMusic();
        watch();
    }

    @Override protected void onStop() {
        started = false;
        handler.removeCallbacks(tick);
        unwatch();
        super.onStop();
    }

    @Override protected void onDestroy() {
        music.stop();
        super.onDestroy();
    }
}
