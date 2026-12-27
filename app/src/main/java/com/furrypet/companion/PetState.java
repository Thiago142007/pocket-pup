package com.furrypet.companion;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Random;

/**
 * Shared persistent state and care logic for the virtual pet across the main room,
 * floating Android screen overlay, and home screen widget.
 */
public class PetState {
    public static final String PREFS_NAME = "pocket_pup_prefs";

    public static final int ROAM_STILL = 0;
    public static final int ROAM_CHILL = 1;
    public static final int ROAM_PLAYFUL = 2;

    private static final String KEY_NAME = "pet_name";
    private static final String KEY_HAPPY = "happy";
    private static final String KEY_HUNGER = "hunger";
    private static final String KEY_ENERGY = "energy";
    private static final String KEY_XP = "xp";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_SLEEPING = "sleeping";
    private static final String KEY_OVERLAY_RUNNING = "overlay_running";
    private static final String KEY_OVERLAY_SIZE_DP = "overlay_size_dp";
    private static final String KEY_ROAM_MODE = "roam_mode";
    private static final String KEY_SPEECH_BUBBLES = "speech_bubbles";
    private static final String KEY_HAPTICS = "haptics";
    private static final String KEY_LAST_TS = "last_ts";
    private static final String KEY_TOTAL_PETS = "total_pets";
    private static final String KEY_TOTAL_TREATS = "total_treats";
    private static final String KEY_LAST_ACTION = "last_action_text";
    private static final String KEY_WIDGET_HAPPY_UNTIL = "widget_happy_until";

    private static final String[] PET_QUIPS = {
            "arf!", "*tail wag*", "pets pls!", "hehe~", "boop!", "<3", "cozy!", "*happy hop*"
    };
    private static final String[] TREAT_QUIPS = {
            "nom nom!", "crunch!", "best snack!", "yummy!", "*munch*", "bone!!"
    };
    private static final String[] PLAY_QUIPS = {
            "zoomies!", "catch!!", "wheee!", "again!", "got it!", "nyoom!"
    };
    private static final String[] SLEEP_QUIPS = {
            "zzZ...", "cozy nap...", "*snore*", "soft dreams..."
    };
    private static final String[] IDLE_QUIPS = {
            "hi!", "got snacks?", "head empty", "pat me?", "bork", "comfy hoodie~", "woof!", "*sniff*"
    };
    private static final Random RNG = new Random();

    public String name;
    public int happy;
    public int hunger;
    public int energy;
    public int xp;
    public int level;
    public boolean sleeping;
    public boolean overlayRunning;
    public int overlaySizeDp;
    public int roamMode;
    public boolean speechBubbles;
    public boolean haptics;
    public int totalPets;
    public int totalTreats;
    public String lastActionText;
    public long widgetHappyUntil;

    private final SharedPreferences prefs;

    private PetState(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static PetState load(Context ctx) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        PetState s = new PetState(p);
        s.name = p.getString(KEY_NAME, "Mochi");
        s.happy = p.getInt(KEY_HAPPY, 88);
        s.hunger = p.getInt(KEY_HUNGER, 82);
        s.energy = p.getInt(KEY_ENERGY, 90);
        s.xp = p.getInt(KEY_XP, 20);
        s.level = p.getInt(KEY_LEVEL, 1);
        s.sleeping = p.getBoolean(KEY_SLEEPING, false);
        s.overlayRunning = p.getBoolean(KEY_OVERLAY_RUNNING, false);
        s.overlaySizeDp = p.getInt(KEY_OVERLAY_SIZE_DP, 108);
        s.roamMode = p.getInt(KEY_ROAM_MODE, ROAM_CHILL);
        s.speechBubbles = p.getBoolean(KEY_SPEECH_BUBBLES, true);
        s.haptics = p.getBoolean(KEY_HAPTICS, true);
        s.totalPets = p.getInt(KEY_TOTAL_PETS, 0);
        s.totalTreats = p.getInt(KEY_TOTAL_TREATS, 0);
        s.lastActionText = p.getString(KEY_LAST_ACTION, "Ready to hang out");
        s.widgetHappyUntil = p.getLong(KEY_WIDGET_HAPPY_UNTIL, 0L);

        s.applyElapsedDecay(p.getLong(KEY_LAST_TS, System.currentTimeMillis()));
        return s;
    }

    private void applyElapsedDecay(long lastTs) {
        long now = System.currentTimeMillis();
        long elapsedMin = (now - lastTs) / 60000L;
        if (elapsedMin >= 2) {
            int capped = (int) Math.min(elapsedMin, 720); // cap at 12h so pet stays cozy
            if (sleeping) {
                energy = clamp(energy + capped / 3, 15, 100);
                hunger = clamp(hunger - capped / 18, 20, 100);
            } else {
                hunger = clamp(hunger - capped / 12, 20, 100);
                happy = clamp(happy - capped / 16, 25, 100);
                energy = clamp(energy - capped / 20, 18, 100);
            }
            save();
        } else if (lastTs == 0) {
            save();
        }
    }

    public void save() {
        prefs.edit()
                .putString(KEY_NAME, name)
                .putInt(KEY_HAPPY, clamp(happy, 0, 100))
                .putInt(KEY_HUNGER, clamp(hunger, 0, 100))
                .putInt(KEY_ENERGY, clamp(energy, 0, 100))
                .putInt(KEY_XP, xp)
                .putInt(KEY_LEVEL, Math.max(1, level))
                .putBoolean(KEY_SLEEPING, sleeping)
                .putBoolean(KEY_OVERLAY_RUNNING, overlayRunning)
                .putInt(KEY_OVERLAY_SIZE_DP, clamp(overlaySizeDp, 68, 160))
                .putInt(KEY_ROAM_MODE, roamMode)
                .putBoolean(KEY_SPEECH_BUBBLES, speechBubbles)
                .putBoolean(KEY_HAPTICS, haptics)
                .putInt(KEY_TOTAL_PETS, totalPets)
                .putInt(KEY_TOTAL_TREATS, totalTreats)
                .putString(KEY_LAST_ACTION, lastActionText)
                .putLong(KEY_WIDGET_HAPPY_UNTIL, widgetHappyUntil)
                .putLong(KEY_LAST_TS, System.currentTimeMillis())
                .apply();
    }

    public boolean givePet() {
        sleeping = false;
        happy = clamp(happy + 9, 0, 100);
        energy = clamp(energy + 1, 0, 100);
        totalPets++;
        lastActionText = "Loved the headpats!";
        widgetHappyUntil = System.currentTimeMillis() + 8000L;
        boolean leveled = addXp(8);
        save();
        return leveled;
    }

    public boolean giveTreat() {
        sleeping = false;
        hunger = clamp(hunger + 22, 0, 100);
        happy = clamp(happy + 11, 0, 100);
        energy = clamp(energy + 4, 0, 100);
        totalTreats++;
        lastActionText = "Crunched a bone treat";
        widgetHappyUntil = System.currentTimeMillis() + 10000L;
        boolean leveled = addXp(14);
        save();
        return leveled;
    }

    public boolean recordPlay() {
        sleeping = false;
        happy = clamp(happy + 12, 0, 100);
        energy = clamp(energy - 5, 10, 100);
        hunger = clamp(hunger - 3, 15, 100);
        lastActionText = "Had fun chasing the ball";
        widgetHappyUntil = System.currentTimeMillis() + 8000L;
        boolean leveled = addXp(12);
        save();
        return leveled;
    }

    public void tickRest(int deltaEnergy) {
        if (sleeping) {
            energy = clamp(energy + deltaEnergy, 0, 100);
            happy = clamp(happy + 1, 0, 100);
            save();
        }
    }

    public void setSleeping(boolean sleep) {
        this.sleeping = sleep;
        this.lastActionText = sleep ? "Taking a cozy nap" : "Wide awake & ready!";
        save();
    }

    public void resetCare() {
        happy = 90;
        hunger = 85;
        energy = 92;
        sleeping = false;
        lastActionText = "Fresh & cozy!";
        save();
    }

    public int xpNeededForNextLevel() {
        return 60 + (level - 1) * 30;
    }

    private boolean addXp(int amount) {
        xp += amount;
        boolean leveled = false;
        while (xp >= xpNeededForNextLevel()) {
            xp -= xpNeededForNextLevel();
            level++;
            leveled = true;
            lastActionText = "Leveled up to Lv " + level + "!";
        }
        return leveled;
    }

    public String getMoodLabel() {
        if (sleeping) return "Napping peacefully";
        if (hunger < 38) return "Hungry for a bone";
        if (energy < 32) return "A little sleepy";
        if (happy >= 85) return "Happy & cozy";
        if (happy >= 60) return "Content & chill";
        return "Wants headpats";
    }

    public int getMoodSpriteRes(boolean overlay) {
        if (sleeping) return overlay ? R.drawable.pet_sleep_ov : R.drawable.pet_sleep;
        if (System.currentTimeMillis() < widgetHappyUntil || happy >= 96) {
            return overlay ? R.drawable.pet_happy_ov : R.drawable.pet_happy;
        }
        return overlay ? R.drawable.pet_idle_ov : R.drawable.pet_idle;
    }

    public static String randomPetQuip() { return PET_QUIPS[RNG.nextInt(PET_QUIPS.length)]; }
    public static String randomTreatQuip() { return TREAT_QUIPS[RNG.nextInt(TREAT_QUIPS.length)]; }
    public static String randomPlayQuip() { return PLAY_QUIPS[RNG.nextInt(PLAY_QUIPS.length)]; }
    public static String randomSleepQuip() { return SLEEP_QUIPS[RNG.nextInt(SLEEP_QUIPS.length)]; }
    public static String randomIdleQuip() { return IDLE_QUIPS[RNG.nextInt(IDLE_QUIPS.length)]; }

    public static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static void setOverlayRunningFlag(Context ctx, boolean running) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        p.edit().putBoolean(KEY_OVERLAY_RUNNING, running).apply();
    }

    public static boolean isOverlayRunningFlag(Context ctx) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return p.getBoolean(KEY_OVERLAY_RUNNING, false);
    }
}
