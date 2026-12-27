package com.furrypet.companion;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/**
 * Cozy Android home screen widget showing the pet's live mood, level, meters,
 * and quick one-tap Pet / Treat buttons right on the launcher.
 */
public class PetWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_WIDGET_PET = "com.furrypet.companion.ACTION_WIDGET_PET";
    public static final String ACTION_WIDGET_TREAT = "com.furrypet.companion.ACTION_WIDGET_TREAT";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_WIDGET_PET.equals(action)) {
            PetState state = PetState.load(context);
            state.givePet();
            refreshAll(context);
        } else if (ACTION_WIDGET_TREAT.equals(action)) {
            PetState state = PetState.load(context);
            state.giveTreat();
            refreshAll(context);
        }
    }

    public static void refreshAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        ComponentName cn = new ComponentName(context, PetWidgetProvider.class);
        int[] ids = mgr.getAppWidgetIds(cn);
        for (int id : ids) {
            updateWidget(context, mgr, id);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager mgr, int id) {
        PetState state = PetState.load(context);
        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_pet);

        rv.setTextViewText(R.id.widget_name, state.name);
        rv.setTextViewText(R.id.widget_level, "Lv " + state.level);
        rv.setTextViewText(R.id.widget_mood, state.getMoodLabel());
        rv.setProgressBar(R.id.widget_happy_bar, 100, state.happy, false);
        rv.setProgressBar(R.id.widget_hunger_bar, 100, state.hunger, false);
        rv.setImageViewResource(R.id.widget_pet_img, state.getMoodSpriteRes(true));

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 100, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        rv.setOnClickPendingIntent(R.id.widget_root, openPi);
        rv.setOnClickPendingIntent(R.id.widget_pet_img, openPi);

        Intent petIntent = new Intent(context, PetWidgetProvider.class);
        petIntent.setAction(ACTION_WIDGET_PET);
        PendingIntent petPi = PendingIntent.getBroadcast(context, 101, petIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        rv.setOnClickPendingIntent(R.id.widget_btn_pet, petPi);

        Intent treatIntent = new Intent(context, PetWidgetProvider.class);
        treatIntent.setAction(ACTION_WIDGET_TREAT);
        PendingIntent treatPi = PendingIntent.getBroadcast(context, 102, treatIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        rv.setOnClickPendingIntent(R.id.widget_btn_treat, treatPi);

        mgr.updateAppWidget(id, rv);
    }
}
