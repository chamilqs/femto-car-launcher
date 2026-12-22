package org.femto.crv;

import android.app.Activity;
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

public final class Home extends Activity {
    private static final String[] DEFAULTS = {
        "com.google.android.apps.maps", "com.nwd.radio",
        "com.nwd.android.music.ui", "com.nwd.bt.music"
    };
    private static final String[] TITLES = {"Mapas", "Radio", "Música", "Bluetooth"};
    private static final int MINT = 0xff48e4b4;
    private boolean browsing;
    private PackageManager pm;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pm = getPackageManager();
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
        button.setText(title);
        button.setTextSize(20);
        button.setTextColor(0xfff2f8ff);
        button.setMaxLines(2);
        button.setMinimumHeight(dp(80));
        button.setOnClickListener(action);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xff182e40);
        shape.setCornerRadius(dp(16));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x5548e4b4), shape, null));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -1, 1);
        size.setMargins(dp(5), dp(5), dp(5), dp(5));
        row.addView(button, size);
        return button;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout line = new LinearLayout(this);
        parent.addView(line, -1, -2);
        return line;
    }

    private void dashboard() {
        browsing = false;
        LinearLayout content = page();
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("HH:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(68);
        clock.setTextColor(MINT);
        clock.setGravity(Gravity.CENTER);
        content.addView(clock);
        TextView hint = new TextView(this);
        hint.setText("FEMTO   /   CR-V     ·     Mantén pulsado para cambiar un acceso");
        hint.setTextSize(16);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, dp(18));
        content.addView(hint);

        LinearLayout line = null;
        for (int i = 0; i < DEFAULTS.length; i++) {
            if (i % 2 == 0) line = row(content);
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
        line = row(content);
        tile(line, "Anterior", v -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        tile(line, "Play / Pausa", v -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)).setTextColor(MINT);
        tile(line, "Siguiente", v -> media(KeyEvent.KEYCODE_MEDIA_NEXT));
        line = row(content);
        tile(line, "Aplicaciones", v -> apps(-1)).setTextColor(MINT);
        tile(line, "Ajustes", v -> open(new Intent(Settings.ACTION_SETTINGS)));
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
        browsing = true;
        LinearLayout content = page();
        tile(row(content), slot < 0 ? "‹  Inicio" : "‹  Cancelar cambio de " + TITLES[slot],
            v -> dashboard()).setTextColor(MINT);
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
}
