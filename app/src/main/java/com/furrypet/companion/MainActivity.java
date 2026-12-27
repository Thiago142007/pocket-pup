package com.furrypet.companion;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ClipDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Cozy full-screen companion room hosting the live interactive pet canvas,
 * sleek top name/level bar, floating bottom care dock, screen overlay toggle,
 * and customization settings dialog.
 */
public class MainActivity extends Activity {
    private static final int REQ_OVERLAY_PERM = 7001;
    private static final int REQ_NOTIF_PERM = 7002;

    private PetState state;
    private RoomPetView roomView;
    private float density;

    private TextView tvName;
    private TextView tvLevel;
    private TextView tvMood;
    private ProgressBar pbHappy;
    private ProgressBar pbHunger;
    private ProgressBar pbEnergy;
    private TextView btnOverlay;
    private TextView btnNap;
    private LinearLayout bottomDock;

    private boolean pendingStartOverlayAfterPerm = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        state = PetState.load(this);

        // Edge-to-edge cozy look over the warm bedroom background
        Window w = getWindow();
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        );
        w.setStatusBarColor(Color.TRANSPARENT);

        buildUi();
        refreshUi();

        if (savedInstanceState == null && state.speechBubbles) {
            roomView.postDelayed(() -> roomView.showBubble(
                    state.sleeping ? PetState.randomSleepQuip() : "hi! tap or drag me~", 2.4f
            ), 350L);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        state = PetState.load(this);
        if (roomView != null) {
            roomView.setStateRef(state);
            roomView.startLoop();
        }
        if (pendingStartOverlayAfterPerm) {
            pendingStartOverlayAfterPerm = false;
            if (Settings.canDrawOverlays(this)) {
                launchOverlayService();
            }
        }
        refreshUi();
    }

    @Override
    protected void onPause() {
        if (roomView != null) {
            roomView.stopLoop();
        }
        super.onPause();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFFF5E6D2);

        // Full-bleed interactive cozy room canvas
        roomView = new RoomPetView(this, state, leveledUp -> runOnUiThread(() -> {
            gentleHaptic(leveledUp ? 32 : 12);
            refreshUi();
            PetWidgetProvider.refreshAll(this);
            if (leveledUp) {
                Toast.makeText(this, state.name + " reached Level " + state.level + "!", Toast.LENGTH_SHORT).show();
            }
        }));
        root.addView(roomView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Top floating header bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        int statusTop = getStatusBarHeight() + dp(10);
        topBar.setPadding(dp(16), statusTop, dp(16), dp(8));

        // Name + Level clickable pill (tap to rename!)
        LinearLayout namePill = new LinearLayout(this);
        namePill.setOrientation(LinearLayout.HORIZONTAL);
        namePill.setGravity(Gravity.CENTER_VERTICAL);
        namePill.setPadding(dp(14), dp(8), dp(12), dp(8));
        namePill.setBackground(roundRect(0xE8FCF8F2, dp(999), 0xFFDDC8B2, dp(1.2f)));
        namePill.setElevation(dp(4));
        namePill.setOnClickListener(v -> showRenameDialog());

        tvName = new TextView(this);
        tvName.setTextColor(0xFF2B1B17);
        tvName.setTextSize(17f);
        tvName.setTypeface(Typeface.DEFAULT_BOLD);
        namePill.addView(tvName);

        tvLevel = new TextView(this);
        tvLevel.setTextColor(0xFF6B4128);
        tvLevel.setTextSize(12f);
        tvLevel.setTypeface(Typeface.DEFAULT_BOLD);
        tvLevel.setPadding(dp(8), dp(2), dp(8), dp(2));
        tvLevel.setBackground(roundRect(0xFFF3E2CE, dp(999), 0, 0));
        LinearLayout.LayoutParams lvlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lvlLp.setMarginStart(dp(8));
        namePill.addView(tvLevel, lvlLp);

        topBar.addView(namePill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View spacer = new View(this);
        topBar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        // Settings gear circle button
        TextView btnGear = new TextView(this);
        btnGear.setText("⚙");
        btnGear.setTextColor(0xFF4A2721);
        btnGear.setTextSize(20f);
        btnGear.setGravity(Gravity.CENTER);
        btnGear.setBackground(roundRect(0xE8FCF8F2, dp(999), 0xFFDDC8B2, dp(1.2f)));
        btnGear.setElevation(dp(4));
        btnGear.setOnClickListener(v -> showSettingsDialog());
        topBar.addView(btnGear, new LinearLayout.LayoutParams(dp(44), dp(44)));

        root.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Bottom cozy floating dock
        bottomDock = new LinearLayout(this);
        bottomDock.setOrientation(LinearLayout.VERTICAL);
        bottomDock.setPadding(dp(18), dp(14), dp(18), dp(18));
        bottomDock.setBackground(roundRect(0xF5FCF8F2, dp(28), 0xFFDDC8B2, dp(1.5f)));
        bottomDock.setElevation(dp(8));

        // Mood line
        tvMood = new TextView(this);
        tvMood.setTextColor(0xFF6B4E3E);
        tvMood.setTextSize(13f);
        tvMood.setTypeface(Typeface.DEFAULT_BOLD);
        tvMood.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams moodLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        moodLp.bottomMargin = dp(10);
        bottomDock.addView(tvMood, moodLp);

        // Slim 3-column stat bars (Happy, Hunger, Energy)
        LinearLayout metersRow = new LinearLayout(this);
        metersRow.setOrientation(LinearLayout.HORIZONTAL);
        pbHappy = makeMeterProgress(0xFFEC6F78);
        pbHunger = makeMeterProgress(0xFFE8A14B);
        pbEnergy = makeMeterProgress(0xFF6EAD7C);
        metersRow.addView(wrapMeter("Happy", pbHappy), weightedLp(1f, 0, dp(5)));
        metersRow.addView(wrapMeter("Full", pbHunger), weightedLp(1f, dp(5), dp(5)));
        metersRow.addView(wrapMeter("Rest", pbEnergy), weightedLp(1f, dp(5), 0));
        LinearLayout.LayoutParams metersLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metersLp.bottomMargin = dp(12);
        bottomDock.addView(metersRow, metersLp);

        // Hero floating screen pet button
        btnOverlay = new TextView(this);
        btnOverlay.setGravity(Gravity.CENTER);
        btnOverlay.setTextSize(15.5f);
        btnOverlay.setTypeface(Typeface.DEFAULT_BOLD);
        btnOverlay.setPadding(dp(18), dp(13), dp(18), dp(13));
        btnOverlay.setOnClickListener(v -> onToggleScreenPetClicked());
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.bottomMargin = dp(10);
        bottomDock.addView(btnOverlay, heroLp);

        // 3 Care action pills
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView btnTreat = makeActionButton("Treat", v -> {
            gentleHaptic(16);
            roomView.dropBoneTreat();
            refreshUi();
        });
        TextView btnPlay = makeActionButton("Play", v -> {
            gentleHaptic(14);
            roomView.tossToyBall();
            refreshUi();
        });
        btnNap = makeActionButton("Nap", v -> {
            boolean next = !state.sleeping;
            state.setSleeping(next);
            roomView.onSleepModeChanged(next);
            gentleHaptic(12);
            syncOverlayIfRunning();
            PetWidgetProvider.refreshAll(this);
            refreshUi();
        });

        actionRow.addView(btnTreat, weightedLp(1f, 0, dp(4)));
        actionRow.addView(btnPlay, weightedLp(1f, dp(4), dp(4)));
        actionRow.addView(btnNap, weightedLp(1f, dp(4), 0));
        bottomDock.addView(actionRow);

        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockLp.setMargins(dp(14), 0, dp(14), dp(16));
        root.addView(bottomDock, dockLp);

        // Give room canvas exact bottom inset so pet always stands comfortably above dock!
        bottomDock.post(() -> roomView.setDockInsetPx(bottomDock.getHeight() + dp(18)));

        setContentView(root);
    }

    private LinearLayout wrapMeter(String label, ProgressBar bar) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11f);
        tv.setTextColor(0xFF7A5C4B);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvLp.bottomMargin = dp(3);
        col.addView(tv, tvLp);
        col.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
        return col;
    }

    private ProgressBar makeMeterProgress(int fillColor) {
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        GradientDrawable track = new GradientDrawable();
        track.setColor(0xFFECE0D2);
        track.setCornerRadius(dp(99));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(fillColor);
        fill.setCornerRadius(dp(99));
        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable ld = new LayerDrawable(new android.graphics.drawable.Drawable[]{track, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        pb.setProgressDrawable(ld);
        return pb;
    }

    private TextView makeActionButton(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(0xFF4A2721);
        tv.setPadding(dp(10), dp(11), dp(10), dp(11));
        tv.setBackground(roundRect(0xFFF3E4D2, dp(16), 0xFFDFC7AE, dp(1f)));
        tv.setOnClickListener(click);
        return tv;
    }

    private LinearLayout.LayoutParams weightedLp(float w, int startDp, int endDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        lp.setMarginStart(startDp);
        lp.setMarginEnd(endDp);
        return lp;
    }

    private void refreshUi() {
        tvName.setText(state.name);
        tvLevel.setText("Lv " + state.level);
        tvMood.setText(state.getMoodLabel() + "  ·  " + state.xp + "/" + state.xpNeededForNextLevel() + " XP");
        pbHappy.setProgress(state.happy);
        pbHunger.setProgress(state.hunger);
        pbEnergy.setProgress(state.energy);
        btnNap.setText(state.sleeping ? "Wake" : "Nap");

        boolean overlayOn = PetState.isOverlayRunningFlag(this);
        if (overlayOn) {
            btnOverlay.setText("Hide from Screen");
            btnOverlay.setTextColor(0xFF4A2721);
            btnOverlay.setBackground(roundRect(0xFFEEDAC4, dp(999), 0xFFCFB396, dp(1.4f)));
        } else {
            btnOverlay.setText("Bring " + state.name + " to Screen");
            btnOverlay.setTextColor(0xFFFFF7EC);
            btnOverlay.setBackground(roundRect(0xFF6B4128, dp(999), 0xFF4A2721, dp(1.2f)));
        }
    }

    private void onToggleScreenPetClicked() {
        gentleHaptic(18);
        if (PetState.isOverlayRunningFlag(this)) {
            Intent stop = new Intent(this, PetOverlayService.class);
            stop.setAction(PetOverlayService.ACTION_STOP);
            startService(stop);
            PetState.setOverlayRunningFlag(this, false);
            refreshUi();
            Toast.makeText(this, state.name + " tucked back into the room!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!Settings.canDrawOverlays(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Allow Screen Pet")
                    .setMessage("To let " + state.name + " wander over your home screen and other apps, enable \"Display over other apps\" for Pocket Pup.")
                    .setPositiveButton("Open Settings", (d, which) -> {
                        pendingStartOverlayAfterPerm = true;
                        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        startActivityForResult(i, REQ_OVERLAY_PERM);
                    })
                    .setNegativeButton("Not now", null)
                    .show();
            return;
        }

        // Request Android 13+ notification permission softly for the control notification
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
        }
        launchOverlayService();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM && Settings.canDrawOverlays(this) && !PetState.isOverlayRunningFlag(this)) {
            launchOverlayService();
        }
    }

    private void launchOverlayService() {
        Intent svc = new Intent(this, PetOverlayService.class);
        svc.setAction(PetOverlayService.ACTION_START);
        startForegroundService(svc);
        PetState.setOverlayRunningFlag(this, true);
        refreshUi();
        Toast.makeText(this, state.name + " is on your screen! Double-tap for quick actions.", Toast.LENGTH_LONG).show();
    }

    private void syncOverlayIfRunning() {
        if (PetState.isOverlayRunningFlag(this)) {
            Intent i = new Intent(this, PetOverlayService.class);
            i.setAction(PetOverlayService.ACTION_REFRESH_SETTINGS);
            startService(i);
        }
    }

    private void showRenameDialog() {
        EditText input = new EditText(this);
        input.setText(state.name);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(18)});
        input.setSelection(input.getText().length());

        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(22), dp(10), dp(22), dp(4));
        wrap.addView(input);

        new AlertDialog.Builder(this)
                .setTitle("Rename your pet")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String next = input.getText().toString().trim();
                    if (!next.isEmpty()) {
                        state.name = next;
                        state.save();
                        refreshUi();
                        syncOverlayIfRunning();
                        PetWidgetProvider.refreshAll(this);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSettingsDialog() {
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dlg.getWindow().setGravity(Gravity.BOTTOM);
            dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(18), dp(22), dp(24));
        sheet.setBackground(roundRect(0xFFFCF8F2, dp(26), 0xFFDDC8B2, dp(1.5f)));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(state.name + " Settings");
        title.setTextColor(0xFF2B1B17);
        title.setTextSize(19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView close = new TextView(this);
        close.setText("Done");
        close.setTextColor(0xFF6B4128);
        close.setTextSize(14f);
        close.setTypeface(Typeface.DEFAULT_BOLD);
        close.setPadding(dp(12), dp(6), dp(12), dp(6));
        close.setOnClickListener(v -> dlg.dismiss());
        header.addView(close);
        sheet.addView(header);

        // Size slider
        TextView szLbl = makeSettingLabel("Screen Pet Size (" + state.overlaySizeDp + " dp)");
        sheet.addView(szLbl);
        SeekBar seek = new SeekBar(this);
        seek.setMax(92); // 68..160
        seek.setProgress(Math.max(0, state.overlaySizeDp - 68));
        seek.setProgressTintList(ColorStateList.valueOf(0xFF6B4128));
        seek.setThumbTintList(ColorStateList.valueOf(0xFF6B4128));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int prog, boolean fromUser) {
                state.overlaySizeDp = 68 + prog;
                szLbl.setText("Screen Pet Size (" + state.overlaySizeDp + " dp)");
                state.save();
                syncOverlayIfRunning();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        sheet.addView(seek);

        // Roam activity selector
        sheet.addView(makeSettingLabel("Screen Roaming"));
        LinearLayout roamRow = new LinearLayout(this);
        roamRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] roamNames = {"Stay Put", "Chill", "Playful"};
        TextView[] roamChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            TextView chip = new TextView(this);
            chip.setText(roamNames[i]);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(13f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setPadding(dp(10), dp(9), dp(10), dp(9));
            roamChips[i] = chip;
            chip.setOnClickListener(v -> {
                state.roamMode = mode;
                state.save();
                styleRoamChips(roamChips, mode);
                syncOverlayIfRunning();
            });
            roamRow.addView(chip, weightedLp(1f, i == 0 ? 0 : dp(4), i == 2 ? 0 : dp(4)));
        }
        styleRoamChips(roamChips, state.roamMode);
        sheet.addView(roamRow);

        // Switches
        sheet.addView(makeSwitchRow("Speech Bubbles", state.speechBubbles, checked -> {
            state.speechBubbles = checked;
            state.save();
            syncOverlayIfRunning();
        }));
        sheet.addView(makeSwitchRow("Gentle Haptics", state.haptics, checked -> {
            state.haptics = checked;
            state.save();
        }));

        // Small helpful hint for widget & double-tap gestures
        TextView tip = new TextView(this);
        tip.setText("Tip: Double-tap your pet on screen for Treat, Play, Nap, or Hide. You can also add the \"Pocket Pup Home\" widget from your launcher!");
        tip.setTextColor(0xFF7A5C4B);
        tip.setTextSize(12.5f);
        tip.setPadding(dp(12), dp(10), dp(12), dp(10));
        tip.setBackground(roundRect(0xFFF5E9DA, dp(14), 0, 0));
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tipLp.topMargin = dp(12);
        sheet.addView(tip, tipLp);

        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(10), dp(10), dp(10), dp(12));
        wrap.addView(sheet);
        dlg.setContentView(wrap);
        dlg.show();
    }

    private void styleRoamChips(TextView[] chips, int selected) {
        for (int i = 0; i < chips.length; i++) {
            boolean active = i == selected;
            chips[i].setTextColor(active ? 0xFFFFF7EC : 0xFF4A2721);
            chips[i].setBackground(roundRect(active ? 0xFF6B4128 : 0xFFF2E3D1, dp(14), active ? 0 : 0xFFDFC7AE, dp(1f)));
        }
    }

    private TextView makeSettingLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF4A2721);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private LinearLayout makeSwitchRow(String label, boolean initial, java.util.function.Consumer<Boolean> onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        row.setLayoutParams(lp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(0xFF2B1B17);
        tv.setTextSize(14f);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setThumbTintList(ColorStateList.valueOf(0xFF6B4128));
        sw.setTrackTintList(ColorStateList.valueOf(0xFFDCC3AA));
        sw.setOnCheckedChangeListener((b, checked) -> onChange.accept(checked));
        row.addView(sw);
        return row;
    }

    private GradientDrawable roundRect(int fill, int radiusPx, int strokeColor, int strokePx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) gd.setStroke(strokePx, strokeColor);
        return gd;
    }

    private void gentleHaptic(long ms) {
        if (!state.haptics) return;
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {}
    }

    private int getStatusBarHeight() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(24);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }
}
