package com.furrypet.companion;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Foreground Android overlay service that places the little furry right on top of the
 * home screen and other apps with wandering, physics dragging/throwing, headpats,
 * bone treats, sleeping Zzzs, speech bubbles, and a double-tap floating quick menu.
 */
public class PetOverlayService extends Service {
    public static final String ACTION_START = "com.furrypet.companion.OVERLAY_START";
    public static final String ACTION_STOP = "com.furrypet.companion.OVERLAY_STOP";
    public static final String ACTION_FEED = "com.furrypet.companion.OVERLAY_FEED";
    public static final String ACTION_TOGGLE_SLEEP = "com.furrypet.companion.OVERLAY_SLEEP";
    public static final String ACTION_PLAY = "com.furrypet.companion.OVERLAY_PLAY";
    public static final String ACTION_REFRESH_SETTINGS = "com.furrypet.companion.OVERLAY_REFRESH";

    private static final String CHANNEL_ID = "pocket_pup_overlay";
    private static final int NOTIF_ID = 4042;
    private static final long FRAME_MS = 16L;

    private WindowManager wm;
    private WindowManager.LayoutParams petLp;
    private OverlayPetView petView;

    private LinearLayout quickMenuView;
    private WindowManager.LayoutParams menuLp;
    private boolean menuVisible = false;

    private Handler handler;
    private PetState state;
    private int screenW = 1080;
    private int screenH = 2200;
    private float density = 2.75f;
    private boolean running = false;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running || petView == null) return;
            petView.stepPhysics(0.016f);
            handler.postDelayed(this, FRAME_MS);
        }
    };

    private final Runnable menuAutoHide = this::hideQuickMenu;

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        handler = new Handler(Looper.getMainLooper());
        state = PetState.load(this);
        updateScreenBounds();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            PetState.setOverlayRunningFlag(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }

        // Start foreground safely for Android 14/15/16
        startForegroundSafe();

        if (!running) {
            state = PetState.load(this);
            attachOverlayView();
            running = true;
            PetState.setOverlayRunningFlag(this, true);
            handler.removeCallbacks(tickRunnable);
            handler.post(tickRunnable);
            PetWidgetProvider.refreshAll(this);
        }

        if (ACTION_FEED.equals(action)) {
            triggerTreat();
        } else if (ACTION_TOGGLE_SLEEP.equals(action)) {
            toggleSleep();
        } else if (ACTION_PLAY.equals(action)) {
            triggerPlayHop();
        } else if (ACTION_REFRESH_SETTINGS.equals(action)) {
            state = PetState.load(this);
            if (petView != null) {
                petView.applySizeAndSettings();
            }
            updateNotification();
        }

        return START_STICKY;
    }

    private void startForegroundSafe() {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void createNotificationChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
        );
        ch.setDescription(getString(R.string.notif_channel_desc));
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        PendingIntent feedPi = servicePi(ACTION_FEED, 2);
        PendingIntent sleepPi = servicePi(ACTION_TOGGLE_SLEEP, 3);
        PendingIntent stopPi = servicePi(ACTION_STOP, 4);

        String title = state.name + " is on your screen";
        String text = state.sleeping ? "Napping softly · Tap actions below" : (state.getMoodLabel() + " · Lv " + state.level);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_bone)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Treat", feedPi).build())
                .addAction(new Notification.Action.Builder(null, state.sleeping ? "Wake" : "Nap", sleepPi).build())
                .addAction(new Notification.Action.Builder(null, "Hide", stopPi).build())
                .build();
    }

    private PendingIntent servicePi(String action, int reqCode) {
        Intent i = new Intent(this, PetOverlayService.class);
        i.setAction(action);
        return PendingIntent.getService(this, reqCode, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && running) {
            nm.notify(NOTIF_ID, buildNotification());
        }
    }

    private void updateScreenBounds() {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        screenW = Math.max(360, dm.widthPixels);
        screenH = Math.max(640, dm.heightPixels);
        density = dm.density;
    }

    private void attachOverlayView() {
        updateScreenBounds();
        petView = new OverlayPetView(this);
        int winW = petView.getWindowWidth();
        int winH = petView.getWindowHeight();

        petLp = new WindowManager.LayoutParams(
                winW,
                winH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
        );
        petLp.gravity = Gravity.TOP | Gravity.START;
        petLp.x = Math.max(0, screenW - winW - (int) (18 * density));
        petLp.y = (int) (screenH - winH - 96 * density);

        wm.addView(petView, petLp);
        petView.syncPositionFromLp();
        petView.showBubble(PetState.randomIdleQuip(), 2.2f);
    }

    private void showQuickMenu() {
        hideQuickMenu();
        if (petLp == null || petView == null) return;

        quickMenuView = new LinearLayout(this);
        quickMenuView.setOrientation(LinearLayout.HORIZONTAL);
        quickMenuView.setGravity(Gravity.CENTER_VERTICAL);
        int padH = (int) (8 * density);
        int padV = (int) (6 * density);
        quickMenuView.setPadding(padH, padV, padH, padV);

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(0xF5FCF8F2);
        pillBg.setCornerRadius(999 * density);
        pillBg.setStroke((int) (1.5f * density), 0xFFD9C3AC);
        quickMenuView.setBackground(pillBg);
        quickMenuView.setElevation(10 * density);

        quickMenuView.addView(makeMenuChip("Treat", 0xFF6B4128, 0xFFFFF7EC, v -> {
            hideQuickMenu();
            triggerTreat();
        }));
        quickMenuView.addView(makeMenuChip("Play", 0xFFF3E4D2, 0xFF3E261B, v -> {
            hideQuickMenu();
            triggerPlayHop();
        }));
        quickMenuView.addView(makeMenuChip(state.sleeping ? "Wake" : "Nap", 0xFFF3E4D2, 0xFF3E261B, v -> {
            hideQuickMenu();
            toggleSleep();
        }));
        quickMenuView.addView(makeMenuChip("Room", 0xFFF3E4D2, 0xFF3E261B, v -> {
            hideQuickMenu();
            Intent i = new Intent(this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        }));
        quickMenuView.addView(makeMenuChip("✕", 0xFFFBE1E1, 0xFFA23640, v -> {
            hideQuickMenu();
            stopSelf();
        }));

        menuLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        menuLp.gravity = Gravity.TOP | Gravity.START;

        quickMenuView.measure(
                View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.AT_MOST)
        );
        int mw = quickMenuView.getMeasuredWidth();
        int mh = quickMenuView.getMeasuredHeight();
        int petCenterX = petLp.x + petLp.width / 2;
        int targetX = Math.max((int) (10 * density), Math.min(screenW - mw - (int) (10 * density), petCenterX - mw / 2));
        int targetY = petLp.y - mh + (int) (8 * density);
        if (targetY < (int) (44 * density)) {
            targetY = petLp.y + petLp.height - (int) (8 * density);
        }
        menuLp.x = targetX;
        menuLp.y = targetY;

        wm.addView(quickMenuView, menuLp);
        menuVisible = true;
        handler.removeCallbacks(menuAutoHide);
        handler.postDelayed(menuAutoHide, 5200L);
    }

    private TextView makeMenuChip(String label, int bgColor, int textColor, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        int ph = (int) (10 * density);
        int pv = (int) (6 * density);
        tv.setPadding(ph, pv, ph, pv);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(999 * density);
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins((int) (2.5f * density), 0, (int) (2.5f * density), 0);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private void hideQuickMenu() {
        handler.removeCallbacks(menuAutoHide);
        if (menuVisible && quickMenuView != null) {
            try {
                wm.removeView(quickMenuView);
            } catch (Exception ignored) {}
            quickMenuView = null;
            menuVisible = false;
        }
    }

    private void triggerTreat() {
        boolean leveled = state.giveTreat();
        if (petView != null) petView.onTreatGiven(leveled);
        gentleHaptic(18);
        updateNotification();
        PetWidgetProvider.refreshAll(this);
    }

    private void triggerPlayHop() {
        boolean leveled = state.recordPlay();
        if (petView != null) petView.onPlayZoomies(leveled);
        gentleHaptic(15);
        updateNotification();
        PetWidgetProvider.refreshAll(this);
    }

    private void toggleSleep() {
        state.setSleeping(!state.sleeping);
        if (petView != null) petView.onSleepToggled(state.sleeping);
        gentleHaptic(12);
        updateNotification();
        PetWidgetProvider.refreshAll(this);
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

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(tickRunnable);
        hideQuickMenu();
        if (petView != null) {
            try {
                wm.removeView(petView);
            } catch (Exception ignored) {}
            petView = null;
        }
        PetState.setOverlayRunningFlag(this, false);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // -------------------------------------------------------------------------
    // Floating Overlay Pet View + Physics + Particle System
    // -------------------------------------------------------------------------
    private static class Particle {
        float x, y, vx, vy, size, life, maxLife, rot;
        int type; // 0 heart, 1 sparkle, 2 bone, 3 zzz
        int color;
    }

    private final class OverlayPetView extends View {
        private final Bitmap bmpIdle;
        private final Bitmap bmpHappy;
        private final Bitmap bmpSleep;
        private final Bitmap bmpBlink;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix drawMatrix = new Matrix();
        private final Random rng = new Random();
        private final List<Particle> particles = new ArrayList<>();

        private float spriteW, spriteH;
        private int winW, winH;

        // World coordinates in screen pixels (top-left of window)
        private float wx, wy;
        private float vx = 0f, vy = 0f;
        private boolean facingRight = false;
        private boolean dragging = false;
        private float dragOffX, dragOffY;
        private float lastRawX, lastRawY;
        private long lastDownTime = 0L;
        private long lastTapUpTime = 0L;
        private float downRawX, downRawY;
        private boolean movedEnough = false;

        // Behavior timers
        private float clock = 0f;
        private float walkTimer = 2.5f;
        private float walkDir = 0f; // -1, 0, 1
        private float blinkTimer = 3.2f;
        private float blinkLeft = 0f;
        private float happyTimer = 0f;
        private float zoomieTimer = 0f;
        private float bonePopTimer = 0f;
        private float zzzTimer = 1.1f;
        private float quipTimer = 8f;
        private float sleepEnergyAccum = 0f;

        // Speech bubble
        private String bubbleText = null;
        private float bubbleTimer = 0f;
        private float bubbleTotal = 1f;

        // Floor clearance from bottom edge
        private float floorMargin;

        OverlayPetView(Context ctx) {
            super(ctx);
            bmpIdle = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_idle_ov);
            bmpHappy = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_happy_ov);
            bmpSleep = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_sleep_ov);
            bmpBlink = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_blink_ov);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            floorMargin = 48f * density;
            computeDimensions();
        }

        private void computeDimensions() {
            int sizeDp = state != null ? state.overlaySizeDp : 108;
            spriteW = sizeDp * density;
            float aspect = (float) bmpIdle.getHeight() / Math.max(1, bmpIdle.getWidth());
            spriteH = spriteW * aspect;
            // Generous transparent canvas headroom for hearts, bone, speech bubble & Zzzs!
            winW = Math.round(spriteW + 58f * density);
            winH = Math.round(spriteH + 62f * density);
        }

        int getWindowWidth() { return winW; }
        int getWindowHeight() { return winH; }

        void syncPositionFromLp() {
            wx = petLp.x;
            wy = petLp.y;
        }

        void applySizeAndSettings() {
            int oldCenterX = petLp.x + petLp.width / 2;
            int oldBottomY = petLp.y + petLp.height;
            computeDimensions();
            petLp.width = winW;
            petLp.height = winH;
            wx = Math.max(-winW * 0.15f, Math.min(screenW - winW * 0.85f, oldCenterX - winW / 2f));
            wy = Math.min(screenH - winH - floorMargin, oldBottomY - winH);
            petLp.x = Math.round(wx);
            petLp.y = Math.round(wy);
            try {
                wm.updateViewLayout(this, petLp);
            } catch (Exception ignored) {}
            if (state.sleeping) {
                walkDir = 0f;
            }
            invalidate();
        }

        void showBubble(String msg, float seconds) {
            if (!state.speechBubbles) return;
            bubbleText = msg;
            bubbleTimer = seconds;
            bubbleTotal = seconds;
        }

        void onHeadpat() {
            boolean leveled = state.givePet();
            happyTimer = 1.9f;
            vy = -210f * density;
            spawnBurst(0, 5);
            spawnBurst(1, leveled ? 10 : 3);
            showBubble(leveled ? "LV " + state.level + "!!" : PetState.randomPetQuip(), 1.8f);
            gentleHaptic(14);
            updateNotification();
            PetWidgetProvider.refreshAll(PetOverlayService.this);
        }

        void onTreatGiven(boolean leveled) {
            happyTimer = 2.4f;
            bonePopTimer = 1.1f;
            vy = -250f * density;
            spawnBurst(2, 1);
            spawnBurst(0, 4);
            spawnBurst(1, leveled ? 12 : 4);
            showBubble(leveled ? "LV " + state.level + "!!" : PetState.randomTreatQuip(), 2.1f);
        }

        void onPlayZoomies(boolean leveled) {
            zoomieTimer = 3.2f;
            happyTimer = 2.6f;
            walkDir = rng.nextBoolean() ? 1f : -1f;
            facingRight = walkDir > 0;
            vx = walkDir * 210f * density;
            vy = -340f * density;
            spawnBurst(1, leveled ? 12 : 6);
            showBubble(leveled ? "LV " + state.level + "!!" : PetState.randomPlayQuip(), 2.0f);
        }

        void onSleepToggled(boolean sleep) {
            if (sleep) {
                walkDir = 0f;
                vx = 0f;
                showBubble(PetState.randomSleepQuip(), 2.2f);
                zzzTimer = 0.5f;
            } else {
                happyTimer = 1.2f;
                vy = -180f * density;
                showBubble("hi again!", 1.6f);
                spawnBurst(1, 3);
            }
        }

        private void spawnBurst(int type, int count) {
            float cx = winW / 2f;
            float topY = winH - spriteH - 6f * density;
            for (int i = 0; i < count; i++) {
                Particle pt = new Particle();
                pt.type = type;
                pt.x = cx + (rng.nextFloat() - 0.5f) * spriteW * 0.72f;
                pt.y = topY + rng.nextFloat() * spriteH * 0.35f;
                pt.vx = (rng.nextFloat() - 0.5f) * 58f * density;
                pt.vy = -(42f + rng.nextFloat() * 58f) * density;
                pt.maxLife = 0.9f + rng.nextFloat() * 0.55f;
                pt.life = pt.maxLife;
                pt.rot = (rng.nextFloat() - 0.5f) * 35f;
                if (type == 0) {
                    pt.size = (9f + rng.nextFloat() * 5f) * density;
                    pt.color = rng.nextBoolean() ? PetGraphics.ROSE : 0xFFFF96A1;
                } else if (type == 1) {
                    pt.size = (7f + rng.nextFloat() * 5f) * density;
                    pt.color = rng.nextBoolean() ? PetGraphics.GOLD : PetGraphics.SKY;
                } else if (type == 2) {
                    pt.x = cx;
                    pt.y = topY + spriteH * 0.1f;
                    pt.vx = (rng.nextFloat() - 0.5f) * 18f * density;
                    pt.vy = -52f * density;
                    pt.size = 24f * density;
                    pt.maxLife = 1.05f;
                    pt.life = pt.maxLife;
                } else {
                    pt.x = cx + spriteW * 0.25f;
                    pt.y = topY + spriteH * 0.18f;
                    pt.vx = (12f + rng.nextFloat() * 14f) * density;
                    pt.vy = -(22f + rng.nextFloat() * 14f) * density;
                    pt.size = (13f + rng.nextFloat() * 7f) * density;
                    pt.maxLife = 1.6f;
                    pt.life = pt.maxLife;
                }
                particles.add(pt);
            }
        }

        void stepPhysics(float dt) {
            clock += dt;
            if (happyTimer > 0) happyTimer = Math.max(0f, happyTimer - dt);
            if (zoomieTimer > 0) zoomieTimer = Math.max(0f, zoomieTimer - dt);
            if (bonePopTimer > 0) bonePopTimer = Math.max(0f, bonePopTimer - dt);
            if (bubbleTimer > 0) bubbleTimer = Math.max(0f, bubbleTimer - dt);

            // Blinking
            blinkTimer -= dt;
            if (blinkTimer <= 0f && !state.sleeping && happyTimer <= 0f) {
                blinkLeft = 0.14f;
                blinkTimer = 2.8f + rng.nextFloat() * 3.8f;
            }
            if (blinkLeft > 0f) blinkLeft -= dt;

            // Sleeping Zzzs + gentle energy recovery
            if (state.sleeping) {
                zzzTimer -= dt;
                if (zzzTimer <= 0f) {
                    spawnBurst(3, 1);
                    zzzTimer = 1.45f;
                }
                sleepEnergyAccum += dt;
                if (sleepEnergyAccum >= 8f) {
                    sleepEnergyAccum = 0f;
                    state.tickRest(2);
                }
            } else {
                // Random gentle idle chatter
                quipTimer -= dt;
                if (quipTimer <= 0f) {
                    quipTimer = 18f + rng.nextFloat() * 20f;
                    if (bubbleTimer <= 0f && state.speechBubbles && !dragging) {
                        showBubble(PetState.randomIdleQuip(), 2.2f);
                    }
                }
            }

            float minX = -winW * 0.12f;
            float maxX = screenW - winW * 0.88f;
            float floorY = screenH - winH - floorMargin;
            float minY = 26f * density;

            if (!dragging) {
                // Gravity + vertical bounce
                vy += 1280f * density * dt;
                wx += vx * dt;
                wy += vy * dt;

                // Soft screen edges bounce
                if (wx < minX) {
                    wx = minX;
                    vx = Math.abs(vx) * 0.6f;
                    walkDir = 1f;
                    facingRight = true;
                } else if (wx > maxX) {
                    wx = maxX;
                    vx = -Math.abs(vx) * 0.6f;
                    walkDir = -1f;
                    facingRight = false;
                }

                if (wy < minY) {
                    wy = minY;
                    vy = Math.abs(vy) * 0.35f;
                }

                boolean onFloor = wy >= floorY - 1f;
                if (wy > floorY) {
                    wy = floorY;
                    if (Math.abs(vy) > 190f * density) {
                        vy = -vy * 0.34f;
                        vx *= 0.72f;
                    } else {
                        vy = 0f;
                    }
                }

                // Autonomous wandering AI on the floor
                if (onFloor && !state.sleeping && state.roamMode != PetState.ROAM_STILL) {
                    if (zoomieTimer > 0f) {
                        float speed = 155f * density;
                        vx = walkDir * speed;
                        if (rng.nextFloat() < 0.045f) {
                            vy = -240f * density;
                        }
                    } else {
                        walkTimer -= dt;
                        if (walkTimer <= 0f) {
                            boolean playful = state.roamMode == PetState.ROAM_PLAYFUL;
                            float moveChance = playful ? 0.78f : 0.48f;
                            if (rng.nextFloat() < moveChance) {
                                walkDir = rng.nextBoolean() ? 1f : -1f;
                                facingRight = walkDir > 0;
                                walkTimer = (playful ? 2.2f : 1.7f) + rng.nextFloat() * 2.4f;
                            } else {
                                walkDir = 0f;
                                walkTimer = (playful ? 1.4f : 2.8f) + rng.nextFloat() * 3.0f;
                            }
                        }
                        float targetSpeed = walkDir * (state.roamMode == PetState.ROAM_PLAYFUL ? 72f : 38f) * density;
                        vx += (targetSpeed - vx) * Math.min(1f, dt * 6f);
                    }
                } else if (onFloor) {
                    vx *= Math.pow(0.08f, dt);
                }

                int nx = Math.round(wx);
                int ny = Math.round(wy);
                if (nx != petLp.x || ny != petLp.y) {
                    petLp.x = nx;
                    petLp.y = ny;
                    try {
                        wm.updateViewLayout(this, petLp);
                    } catch (Exception ignored) {}
                }
            }

            // Step particles
            Iterator<Particle> it = particles.iterator();
            while (it.hasNext()) {
                Particle pt = it.next();
                pt.life -= dt;
                if (pt.life <= 0f) {
                    it.remove();
                    continue;
                }
                pt.x += pt.vx * dt;
                pt.y += pt.vy * dt;
                if (pt.type == 2) {
                    pt.vy += 120f * density * dt;
                    pt.rot += 110f * dt;
                } else if (pt.type == 3) {
                    pt.x += (float) Math.sin(clock * 4f + pt.size) * 8f * density * dt;
                } else {
                    pt.vy += 20f * density * dt;
                }
            }

            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = winW / 2f;
            float footY = winH - 10f * density;
            float floorY = screenH - winH - floorMargin;
            float airHeight = Math.max(0f, floorY - wy);
            float shadowScale = Math.max(0.45f, 1f - airHeight / (280f * density));

            // Soft contact shadow directly under her feet
            if (!dragging) {
                PetGraphics.drawShadowOval(
                        canvas, cx, footY + 2f * density,
                        spriteW * 0.30f * shadowScale,
                        spriteW * 0.06f * shadowScale,
                        (int) (68 * shadowScale), paint
                );
            }

            // Choose active expression sprite
            Bitmap active = bmpIdle;
            if (happyTimer > 0f || bonePopTimer > 0f) {
                active = bmpHappy;
            } else if (state.sleeping) {
                active = bmpSleep;
            } else if (blinkLeft > 0f) {
                active = bmpBlink;
            }

            // Squash, stretch, hop & dangle animations anchored at feet!
            float sx = 1f, sy = 1f, tilt = 0f, hopY = 0f;
            boolean isWalking = Math.abs(vx) > 8f * density && !dragging && !state.sleeping;
            if (dragging) {
                sx = 0.94f;
                sy = 1.07f;
                tilt = (float) Math.sin(clock * 11f) * 9f;
            } else if (state.sleeping) {
                float b = (float) Math.sin(clock * 2.1f);
                sx = 1.03f + b * 0.025f;
                sy = 0.96f - b * 0.025f;
                tilt = (float) Math.sin(clock * 1.1f) * 2.2f;
            } else if (isWalking) {
                float gait = Math.abs((float) Math.sin(clock * (zoomieTimer > 0 ? 15f : 9.5f)));
                hopY = -gait * (zoomieTimer > 0 ? 12f : 6.5f) * density;
                tilt = (float) Math.sin(clock * (zoomieTimer > 0 ? 15f : 9.5f)) * 5.2f;
                sx = 1f + (0.5f - gait) * 0.05f;
                sy = 1f - (0.5f - gait) * 0.05f;
            } else {
                float breath = (float) Math.sin(clock * 2.8f);
                sx = 1f - breath * 0.018f;
                sy = 1f + breath * 0.022f;
            }

            drawMatrix.reset();
            float baseScaleX = spriteW / Math.max(1, active.getWidth());
            float baseScaleY = spriteH / Math.max(1, active.getHeight());
            float flip = facingRight ? -1f : 1f;
            // Center sprite at (0,0) foot baseline, apply squash/flip/tilt, move to (cx, footY + hopY)
            drawMatrix.postTranslate(-active.getWidth() / 2f, -active.getHeight());
            drawMatrix.postScale(baseScaleX * sx * flip, baseScaleY * sy);
            drawMatrix.postRotate(tilt);
            drawMatrix.postTranslate(cx, footY + hopY);

            canvas.drawBitmap(active, drawMatrix, paint);

            // Particles (hearts, sparkles, bone treat pop, Zzzs)
            for (Particle pt : particles) {
                float ratio = Math.max(0f, Math.min(1f, pt.life / pt.maxLife));
                int alpha = (int) (ratio < 0.3f ? (ratio / 0.3f) * 255f : 255f);
                if (pt.type == 0) {
                    PetGraphics.drawHeart(canvas, pt.x, pt.y, pt.size, pt.color, alpha, bubblePaint);
                } else if (pt.type == 1) {
                    PetGraphics.drawSparkle(canvas, pt.x, pt.y, pt.size, pt.color, alpha, bubblePaint);
                } else if (pt.type == 2) {
                    PetGraphics.drawBone(canvas, pt.x, pt.y, pt.size, pt.rot, alpha, bubblePaint);
                } else {
                    PetGraphics.drawZzz(canvas, pt.x, pt.y, pt.size, alpha, textPaint);
                }
            }

            // Cozy rounded speech bubble
            if (bubbleTimer > 0f && bubbleText != null && state.speechBubbles) {
                float fade = bubbleTimer < 0.35f ? bubbleTimer / 0.35f : 1f;
                float pop = bubbleTotal - bubbleTimer < 0.12f ? (bubbleTotal - bubbleTimer) / 0.12f : 1f;
                float bTopY = footY + hopY - spriteH * sy - 2f * density;
                PetGraphics.drawSpeechBubble(canvas, bubbleText, cx, bTopY, density, fade * pop, bubblePaint, textPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            float rx = ev.getRawX();
            float ry = ev.getRawY();
            long now = ev.getEventTime();

            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    movedEnough = false;
                    vx = 0f;
                    vy = 0f;
                    downRawX = rx;
                    downRawY = ry;
                    lastRawX = rx;
                    lastRawY = ry;
                    lastDownTime = now;
                    dragOffX = rx - petLp.x;
                    dragOffY = ry - petLp.y;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = rx - downRawX;
                    float dy = ry - downRawY;
                    if (Math.hypot(dx, dy) > 10f * density) {
                        movedEnough = true;
                        hideQuickMenu();
                    }
                    if (movedEnough) {
                        float stepX = rx - lastRawX;
                        float stepY = ry - lastRawY;
                        // Smooth throw velocity estimate
                        vx = stepX * 36f;
                        vy = stepY * 36f;
                        facingRight = stepX > 1.5f || (Math.abs(stepX) <= 1.5f && facingRight);
                        wx = rx - dragOffX;
                        wy = ry - dragOffY;
                        petLp.x = Math.round(wx);
                        petLp.y = Math.round(wy);
                        try {
                            wm.updateViewLayout(this, petLp);
                        } catch (Exception ignored) {}
                    }
                    lastRawX = rx;
                    lastRawY = ry;
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    if (!movedEnough && (now - lastDownTime) < 420L) {
                        // Single tap vs double tap!
                        if ((now - lastTapUpTime) < 300L) {
                            showQuickMenu();
                        } else {
                            onHeadpat();
                        }
                        lastTapUpTime = now;
                    } else {
                        // Cap throw velocity gently so she never vanishes!
                        float maxV = 980f * density;
                        vx = Math.max(-maxV, Math.min(maxV, vx));
                        vy = Math.max(-maxV, Math.min(maxV, vy));
                        if (Math.hypot(vx, vy) > 420f * density) {
                            showBubble("wheee!", 1.1f);
                        }
                    }
                    return true;
            }
            return super.onTouchEvent(ev);
        }
    }
}
