package com.furrypet.companion;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Full-screen interactive cozy bedroom view where the pet stands on the cocoa rug,
 * responds to headpats, dragging/throwing, falling bone treats, bouncing toy balls,
 * and peaceful nighttime sleep mode with rising Zzzs and warm dust motes.
 */
public class RoomPetView extends View implements Choreographer.FrameCallback {
    public interface Listener {
        void onStateChanged(boolean leveledUp);
    }

    private static class Particle {
        float x, y, vx, vy, size, life, maxLife, rot;
        int type; // 0 heart, 1 sparkle, 2 crumb, 3 zzz
        int color;
    }

    private static class DustMote {
        float x, y, r, speed, phase, alpha;
    }

    private final Bitmap bgRoom;
    private final Bitmap bmpIdle;
    private final Bitmap bmpHappy;
    private final Bitmap bmpSleep;
    private final Bitmap bmpBlink;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix drawMatrix = new Matrix();
    private final RectF bgDst = new RectF();
    private final Random rng = new Random();

    private final List<Particle> particles = new ArrayList<>();
    private final List<DustMote> motes = new ArrayList<>();

    private PetState state;
    private Listener listener;
    private float density;
    private int viewW = 1, viewH = 1;
    private boolean running = false;
    private long lastFrameNs = 0L;
    private float clock = 0f;

    // Pet physics in room coordinates (px, py = foot center)
    private float px, py;
    private float vx = 0f, vy = 0f;
    private float petH = 220f, petW = 165f;
    private float floorY = 600f;
    private float dockInsetPx = 0f;
    private boolean facingRight = false;
    private boolean dragging = false;
    private float downX, downY, lastX, lastY;
    private long downTime = 0L;
    private boolean moved = false;

    // Autonomous behavior
    private float walkTimer = 2.6f;
    private float walkTargetX = 0f;
    private boolean hasWalkTarget = false;
    private float blinkTimer = 2.5f;
    private float blinkLeft = 0f;
    private float happyTimer = 0f;
    private float zzzTimer = 0.9f;
    private float chompTimer = 0f;
    private float nightBlend = 0f; // 0 day -> 1 cozy amber night
    private float sleepRestAccum = 0f;

    // Interactive props: bone treat & bouncy ball
    private boolean boneActive = false;
    private float bx, by, bvx, bvy, brot;

    private boolean ballActive = false;
    private float tx, ty, tvx, tvy, trot, ballTimer = 0f;

    // Speech bubble
    private String bubbleText = null;
    private float bubbleTimer = 0f;
    private float bubbleTotal = 1f;

    public RoomPetView(Context ctx, PetState state, Listener listener) {
        super(ctx);
        this.state = state;
        this.listener = listener;
        this.density = ctx.getResources().getDisplayMetrics().density;

        bgRoom = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.bg_cozy_room);
        bmpIdle = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_idle);
        bmpHappy = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_happy);
        bmpSleep = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_sleep);
        bmpBlink = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.pet_blink);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        this.nightBlend = state.sleeping ? 1f : 0f;

        for (int i = 0; i < 20; i++) {
            DustMote m = new DustMote();
            m.x = rng.nextFloat();
            m.y = rng.nextFloat() * 0.72f;
            m.r = (1.6f + rng.nextFloat() * 2.8f) * density;
            m.speed = 0.008f + rng.nextFloat() * 0.014f;
            m.phase = rng.nextFloat() * 6.28f;
            m.alpha = 0.25f + rng.nextFloat() * 0.45f;
            motes.add(m);
        }
    }

    public void setStateRef(PetState s) {
        this.state = s;
    }

    public void setDockInsetPx(float inset) {
        this.dockInsetPx = inset;
        recomputeLayout();
    }

    public void startLoop() {
        if (!running) {
            running = true;
            lastFrameNs = 0L;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    public void stopLoop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = Math.max(1, w);
        viewH = Math.max(1, h);
        recomputeLayout();
        if (oldw == 0 || oldh == 0) {
            px = viewW * 0.56f; // cozy right-ish spot right on the braided cocoa rug!
            py = floorY;
        }
    }

    private void recomputeLayout() {
        // Compute cover-fit rect for the 9:16 cozy room background
        float bgRatio = (float) bgRoom.getWidth() / Math.max(1, bgRoom.getHeight());
        float vwRatio = (float) viewW / Math.max(1, viewH);
        if (vwRatio > bgRatio) {
            float dh = viewW / bgRatio;
            bgDst.set(0, (viewH - dh) * 0.42f, viewW, (viewH - dh) * 0.42f + dh);
        } else {
            float dw = viewH * bgRatio;
            bgDst.set((viewW - dw) * 0.5f, 0, (viewW - dw) * 0.5f + dw, viewH);
        }

        // Pet stands nicely above the bottom floating dock on the wooden floor / rug
        float usableH = Math.max(280f * density, viewH - dockInsetPx);
        petH = Math.min(viewW * 0.62f, usableH * 0.44f);
        float spriteAspect = (float) bmpIdle.getWidth() / Math.max(1, bmpIdle.getHeight());
        petW = petH * spriteAspect;
        floorY = usableH - 18f * density;
        if (py > floorY || py < 80f) py = floorY;
        px = Math.max(petW * 0.45f, Math.min(viewW - petW * 0.45f, px));
    }

    public void showBubble(String text, float seconds) {
        if (!state.speechBubbles) return;
        bubbleText = text;
        bubbleTimer = seconds;
        bubbleTotal = seconds;
    }

    public void dropBoneTreat() {
        boneActive = true;
        bx = viewW * (0.25f + rng.nextFloat() * 0.5f);
        by = 90f * density;
        bvx = (px - bx) * 0.65f;
        bvy = 110f * density;
        brot = (rng.nextFloat() - 0.5f) * 30f;
        if (state.sleeping) {
            state.setSleeping(false);
        }
        showBubble("ooh! snack!", 1.4f);
    }

    public void tossToyBall() {
        ballActive = true;
        ballTimer = 7.5f;
        boolean fromLeft = rng.nextBoolean();
        tx = fromLeft ? 48f * density : viewW - 48f * density;
        ty = floorY - 140f * density;
        tvx = (fromLeft ? 1f : -1f) * (240f + rng.nextFloat() * 90f) * density;
        tvy = -210f * density;
        trot = 0f;
        boolean leveled = state.recordPlay();
        happyTimer = 2.0f;
        showBubble(leveled ? "LEVEL " + state.level + "!" : PetState.randomPlayQuip(), 1.9f);
        if (leveled) spawnBurst(1, 16, px, py - petH * 0.65f);
        if (listener != null) listener.onStateChanged(leveled);
    }

    public void onSleepModeChanged(boolean sleep) {
        if (sleep) {
            hasWalkTarget = false;
            ballActive = false;
            vx = 0f;
            showBubble(PetState.randomSleepQuip(), 2.2f);
            zzzTimer = 0.45f;
        } else {
            happyTimer = 1.4f;
            vy = -220f * density;
            showBubble("good morning~", 1.7f);
            spawnBurst(1, 5, px, py - petH * 0.6f);
        }
    }

    public void celebrateLevelUp() {
        happyTimer = 2.8f;
        vy = -310f * density;
        spawnBurst(0, 8, px, py - petH * 0.6f);
        spawnBurst(1, 16, px, py - petH * 0.65f);
        showBubble("LEVEL " + state.level + "!!", 2.4f);
    }

    private void spawnBurst(int type, int count, float cx, float cy) {
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            p.type = type;
            p.x = cx + (rng.nextFloat() - 0.5f) * petW * 0.7f;
            p.y = cy + (rng.nextFloat() - 0.5f) * petH * 0.25f;
            p.vx = (rng.nextFloat() - 0.5f) * 95f * density;
            p.vy = -(55f + rng.nextFloat() * 95f) * density;
            p.maxLife = 0.9f + rng.nextFloat() * 0.6f;
            p.life = p.maxLife;
            if (type == 0) {
                p.size = (11f + rng.nextFloat() * 7f) * density;
                p.color = rng.nextBoolean() ? PetGraphics.ROSE : 0xFFFF9CA7;
            } else if (type == 1) {
                p.size = (8f + rng.nextFloat() * 7f) * density;
                p.color = rng.nextBoolean() ? PetGraphics.GOLD : PetGraphics.SKY;
            } else if (type == 2) {
                p.size = (3.5f + rng.nextFloat() * 3f) * density;
                p.color = 0xFFFFF4E0;
                p.vy = -(35f + rng.nextFloat() * 65f) * density;
                p.maxLife = 0.55f + rng.nextFloat() * 0.25f;
                p.life = p.maxLife;
            } else {
                p.x = cx + petW * 0.24f;
                p.y = py - petH * 0.78f;
                p.vx = (14f + rng.nextFloat() * 14f) * density;
                p.vy = -(28f + rng.nextFloat() * 16f) * density;
                p.size = (18f + rng.nextFloat() * 10f) * density;
                p.maxLife = 1.9f;
                p.life = p.maxLife;
            }
            particles.add(p);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        float dt = lastFrameNs == 0L ? 0.016f : (frameTimeNanos - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = frameTimeNanos;
        dt = Math.min(0.05f, Math.max(0.001f, dt));
        step(dt);
        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void step(float dt) {
        clock += dt;
        if (happyTimer > 0) happyTimer = Math.max(0f, happyTimer - dt);
        if (chompTimer > 0) chompTimer = Math.max(0f, chompTimer - dt);
        if (bubbleTimer > 0) bubbleTimer = Math.max(0f, bubbleTimer - dt);

        float targetNight = state.sleeping ? 1f : 0f;
        nightBlend += (targetNight - nightBlend) * Math.min(1f, dt * 3.5f);

        // Natural blinking
        blinkTimer -= dt;
        if (blinkTimer <= 0f && !state.sleeping && happyTimer <= 0f) {
            blinkLeft = 0.14f;
            blinkTimer = 2.6f + rng.nextFloat() * 3.6f;
        }
        if (blinkLeft > 0f) blinkLeft -= dt;

        // Ambient dust motes
        for (DustMote m : motes) {
            m.y -= m.speed * dt;
            m.x += (float) Math.sin(clock * 0.7f + m.phase) * 0.006f * dt;
            if (m.y < -0.02f) {
                m.y = 0.72f;
                m.x = rng.nextFloat();
            }
        }

        // Sleep Zzzs & energy recovery
        if (state.sleeping) {
            zzzTimer -= dt;
            if (zzzTimer <= 0f) {
                spawnBurst(3, 1, px, py - petH * 0.8f);
                zzzTimer = 1.35f;
            }
            sleepRestAccum += dt;
            if (sleepRestAccum >= 6f) {
                sleepRestAccum = 0f;
                state.tickRest(3);
                if (listener != null) listener.onStateChanged(false);
            }
        }

        // Bone treat physics
        if (boneActive) {
            bvy += 980f * density * dt;
            bx += bvx * dt;
            by += bvy * dt;
            brot += bvx * 0.45f * dt;
            float bFloor = floorY - 12f * density;
            if (by > bFloor) {
                by = bFloor;
                bvy = Math.abs(bvy) > 90f * density ? -bvy * 0.42f : 0f;
                bvx *= 0.78f;
            }
            bx = Math.max(36f * density, Math.min(viewW - 36f * density, bx));

            // Pet chases the bone!
            if (!dragging) {
                walkTargetX = bx;
                hasWalkTarget = true;
            }
            if (Math.abs(bx - px) < petW * 0.36f && Math.abs(by - (py - 28f * density)) < petH * 0.48f) {
                boneActive = false;
                chompTimer = 1.0f;
                happyTimer = 2.4f;
                vy = -210f * density;
                boolean leveled = state.giveTreat();
                spawnBurst(2, 9, bx, by);
                spawnBurst(0, 6, px, py - petH * 0.65f);
                if (leveled) {
                    spawnBurst(1, 16, px, py - petH * 0.7f);
                    showBubble("LEVEL " + state.level + "!!", 2.3f);
                } else {
                    showBubble(PetState.randomTreatQuip(), 1.9f);
                }
                if (listener != null) listener.onStateChanged(leveled);
            }
        }

        // Toy ball physics
        if (ballActive) {
            ballTimer -= dt;
            float br = 19f * density;
            tvy += 940f * density * dt;
            tx += tvx * dt;
            ty += tvy * dt;
            trot += tvx * 0.7f * dt;
            if (tx < br + 12f * density) {
                tx = br + 12f * density;
                tvx = Math.abs(tvx) * 0.85f;
            } else if (tx > viewW - br - 12f * density) {
                tx = viewW - br - 12f * density;
                tvx = -Math.abs(tvx) * 0.85f;
            }
            if (ty > floorY - br) {
                ty = floorY - br;
                tvy = Math.abs(tvy) > 100f * density ? -tvy * 0.72f : -160f * density;
                tvx *= 0.94f;
            }
            // Pet zooms after ball & boops it!
            if (!dragging && !boneActive) {
                walkTargetX = tx;
                hasWalkTarget = true;
                if (Math.abs(tx - px) < petW * 0.36f && ty > py - petH * 0.65f) {
                    tvx = (tx >= px ? 1f : -1f) * (240f + rng.nextFloat() * 110f) * density;
                    tvy = -(310f + rng.nextFloat() * 90f) * density;
                    vy = -170f * density;
                    spawnBurst(1, 3, tx, ty);
                    happyTimer = Math.max(happyTimer, 1.0f);
                }
            }
            if (ballTimer <= 0f) {
                ballActive = false;
                hasWalkTarget = false;
            }
        }

        // Pet physics
        if (!dragging) {
            vy += 1260f * density * dt;
            px += vx * dt;
            py += vy * dt;

            float minX = petW * 0.42f;
            float maxX = viewW - petW * 0.42f;
            if (px < minX) { px = minX; vx = Math.abs(vx) * 0.5f; }
            if (px > maxX) { px = maxX; vx = -Math.abs(vx) * 0.5f; }

            boolean onFloor = false;
            if (py >= floorY) {
                py = floorY;
                if (Math.abs(vy) > 190f * density) {
                    vy = -vy * 0.30f;
                    vx *= 0.75f;
                } else {
                    vy = 0f;
                    onFloor = true;
                }
            }

            if (onFloor && !state.sleeping) {
                if (hasWalkTarget) {
                    float dx = walkTargetX - px;
                    if (Math.abs(dx) < 12f * density) {
                        hasWalkTarget = false;
                        vx *= 0.7f;
                    } else {
                        float speed = (ballActive || boneActive) ? 195f * density : 56f * density;
                        float targetVx = Math.signum(dx) * speed;
                        vx += (targetVx - vx) * Math.min(1f, dt * 8f);
                        facingRight = dx > 0f;
                    }
                } else {
                    walkTimer -= dt;
                    if (walkTimer <= 0f) {
                        if (rng.nextFloat() < 0.65f) {
                            walkTargetX = minX + rng.nextFloat() * Math.max(20f, maxX - minX);
                            hasWalkTarget = true;
                            walkTimer = 2.8f + rng.nextFloat() * 3.0f;
                        } else {
                            walkTimer = 2.0f + rng.nextFloat() * 2.5f;
                        }
                    }
                    vx *= Math.pow(0.06f, dt);
                }
            } else if (onFloor) {
                vx *= Math.pow(0.05f, dt);
            }
        }

        // Particles
        Iterator<Particle> it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.life -= dt;
            if (p.life <= 0f) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            if (p.type == 2) {
                p.vy += 260f * density * dt;
            } else if (p.type == 3) {
                p.x += (float) Math.sin(clock * 3.2f + p.size) * 10f * density * dt;
            } else {
                p.vy += 30f * density * dt;
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // 1. Cozy illustrated bedroom background
        canvas.drawBitmap(bgRoom, null, bgDst, paint);

        // 2. Gentle golden dust motes floating in sunbeams
        fxPaint.setStyle(Paint.Style.FILL);
        for (DustMote m : motes) {
            float tw = 0.6f + 0.4f * (float) Math.sin(clock * 1.9f + m.phase);
            int color = nightBlend > 0.5f ? 0xFFFFE59E : 0xFFFFF8E6;
            fxPaint.setColor(color);
            fxPaint.setAlpha((int) (m.alpha * tw * 175));
            canvas.drawCircle(m.x * viewW, m.y * viewH, m.r, fxPaint);
        }
        fxPaint.setAlpha(255);

        // 3. Soft cozy nighttime wash when napping
        if (nightBlend > 0.01f) {
            canvas.drawColor(Color.argb((int) (nightBlend * 112), 40, 26, 22));
        }

        // 4. Ground contact shadow
        float airH = Math.max(0f, floorY - py);
        float shScale = Math.max(0.42f, 1f - airH / (320f * density));
        PetGraphics.drawShadowOval(canvas, px, floorY + 2f * density, petW * 0.34f * shScale, petW * 0.068f * shScale, (int) (72 * shScale), fxPaint);

        // 5. Interactive props behind/beside feet
        if (boneActive) {
            PetGraphics.drawShadowOval(canvas, bx, floorY + 2f * density, 16f * density, 4f * density, 52, fxPaint);
            PetGraphics.drawBone(canvas, bx, by, 38f * density, brot, 255, fxPaint);
        }
        if (ballActive) {
            float br = 19f * density;
            PetGraphics.drawShadowOval(canvas, tx, floorY + 2f * density, br * 0.85f, br * 0.22f, 55, fxPaint);
            PetGraphics.drawToyBall(canvas, tx, ty, br, trot, fxPaint);
        }

        // 6. Active character expression sprite
        Bitmap active = bmpIdle;
        if (happyTimer > 0f || chompTimer > 0f) {
            active = bmpHappy;
        } else if (state.sleeping) {
            active = bmpSleep;
        } else if (blinkLeft > 0f) {
            active = bmpBlink;
        }

        float sx = 1f, sy = 1f, tilt = 0f, hopY = 0f;
        boolean walking = Math.abs(vx) > 10f * density && !dragging && !state.sleeping;
        if (dragging) {
            sx = 0.94f;
            sy = 1.07f;
            tilt = (float) Math.sin(clock * 11f) * 8f;
        } else if (chompTimer > 0f) {
            float ch = (float) Math.sin(clock * 28f);
            sx = 1.04f + ch * 0.05f;
            sy = 0.96f - ch * 0.05f;
        } else if (state.sleeping) {
            float br = (float) Math.sin(clock * 2.0f);
            sx = 1.03f + br * 0.025f;
            sy = 0.96f - br * 0.025f;
            tilt = (float) Math.sin(clock * 1.0f) * 2.0f;
        } else if (walking) {
            float speedFactor = (ballActive || boneActive) ? 14f : 8.5f;
            float gait = Math.abs((float) Math.sin(clock * speedFactor));
            hopY = -gait * ((ballActive || boneActive) ? 14f : 7f) * density;
            tilt = (float) Math.sin(clock * speedFactor) * 5.0f;
            sx = 1f + (0.5f - gait) * 0.05f;
            sy = 1f - (0.5f - gait) * 0.05f;
        } else {
            float breath = (float) Math.sin(clock * 2.6f);
            sx = 1f - breath * 0.017f;
            sy = 1f + breath * 0.021f;
        }

        drawMatrix.reset();
        float scX = petW / Math.max(1, active.getWidth());
        float scY = petH / Math.max(1, active.getHeight());
        float flip = facingRight ? -1f : 1f;
        drawMatrix.postTranslate(-active.getWidth() / 2f, -active.getHeight());
        drawMatrix.postScale(scX * sx * flip, scY * sy);
        drawMatrix.postRotate(tilt);
        drawMatrix.postTranslate(px, py + hopY);
        canvas.drawBitmap(active, drawMatrix, paint);

        // 7. Particles
        for (Particle p : particles) {
            float r = Math.max(0f, Math.min(1f, p.life / p.maxLife));
            int a = (int) (r < 0.35f ? (r / 0.35f) * 255f : 255f);
            if (p.type == 0) {
                PetGraphics.drawHeart(canvas, p.x, p.y, p.size, p.color, a, fxPaint);
            } else if (p.type == 1) {
                PetGraphics.drawSparkle(canvas, p.x, p.y, p.size, p.color, a, fxPaint);
            } else if (p.type == 2) {
                fxPaint.setStyle(Paint.Style.FILL);
                fxPaint.setColor(p.color);
                fxPaint.setAlpha(a);
                canvas.drawCircle(p.x, p.y, p.size, fxPaint);
            } else {
                PetGraphics.drawZzz(canvas, p.x, p.y, p.size, a, textPaint);
            }
        }

        // 8. Speech bubble
        if (bubbleTimer > 0f && bubbleText != null && state.speechBubbles) {
            float fade = bubbleTimer < 0.35f ? bubbleTimer / 0.35f : 1f;
            float pop = bubbleTotal - bubbleTimer < 0.14f ? (bubbleTotal - bubbleTimer) / 0.14f : 1f;
            PetGraphics.drawSpeechBubble(canvas, bubbleText, px, py + hopY - petH * sy - 6f * density, density, fade * pop, fxPaint, textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        float x = ev.getX();
        float y = ev.getY();
        boolean hitPet = Math.abs(x - px) < petW * 0.56f && y >= py - petH * 1.05f && y <= py + 24f * density;

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                lastX = x;
                lastY = y;
                downTime = ev.getEventTime();
                moved = false;
                if (hitPet) {
                    dragging = true;
                    hasWalkTarget = false;
                    vx = 0f;
                    vy = 0f;
                    return true;
                }
                // Tapping open floor invites her to walk over!
                if (!state.sleeping && y < floorY + 20f * density) {
                    if (ballActive) {
                        // Bounce ball toward tap!
                        tvx = (x - tx) * 2.2f;
                        tvy = -340f * density;
                    } else {
                        walkTargetX = Math.max(petW * 0.42f, Math.min(viewW - petW * 0.42f, x));
                        hasWalkTarget = true;
                    }
                    return true;
                }
                return false;

            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    if (Math.hypot(x - downX, y - downY) > 10f * density) moved = true;
                    float dx = x - lastX;
                    float dy = y - lastY;
                    vx = dx * 36f;
                    vy = dy * 36f;
                    facingRight = dx > 1.5f || (Math.abs(dx) <= 1.5f && facingRight);
                    px = Math.max(petW * 0.35f, Math.min(viewW - petW * 0.35f, x));
                    py = Math.max(petH * 0.85f, Math.min(floorY, y + petH * 0.42f));
                    lastX = x;
                    lastY = y;
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    if (!moved && (ev.getEventTime() - downTime) < 420L) {
                        boolean leveled = state.givePet();
                        happyTimer = 2.0f;
                        vy = -240f * density;
                        spawnBurst(0, 6, px, py - petH * 0.65f);
                        spawnBurst(1, leveled ? 14 : 3, px, py - petH * 0.7f);
                        showBubble(leveled ? "LEVEL " + state.level + "!!" : PetState.randomPetQuip(), 1.9f);
                        if (listener != null) listener.onStateChanged(leveled);
                    } else {
                        float maxV = 980f * density;
                        vx = Math.max(-maxV, Math.min(maxV, vx));
                        vy = Math.max(-maxV, Math.min(maxV, vy));
                        if (Math.hypot(vx, vy) > 400f * density) {
                            showBubble("wheee!", 1.2f);
                        }
                    }
                    return true;
                }
                break;
        }
        return super.onTouchEvent(ev);
    }
}
