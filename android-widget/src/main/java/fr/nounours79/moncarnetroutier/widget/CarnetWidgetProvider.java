package fr.nounours79.moncarnetroutier.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;
import fr.nounours79.moncarnetroutier.test.R;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CarnetWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_REFRESH = "fr.nounours79.moncarnetroutier.widget.REFRESH";
    public static final String ACTION_EDIT = "fr.nounours79.moncarnetroutier.widget.EDIT";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) show(context, manager, id, "Actualisation…", "—", "—", "—", "—", "Frais de route : —", "");
        BroadcastReceiver.PendingResult pending = goAsync();
        refreshAsync(context, ids, pending);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (intent != null && ACTION_EDIT.equals(intent.getAction())) {
            Intent edit = new Intent(context, WidgetEditActivity.class);
            edit.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(edit);
            return;
        }
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            PendingResult pending = goAsync();
            int[] ids = AppWidgetManager.getInstance(context)
                    .getAppWidgetIds(new ComponentName(context, CarnetWidgetProvider.class));
            refreshAsync(context, ids, pending);
            return;
        }
        super.onReceive(context, intent);
    }

    public static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, CarnetWidgetProvider.class));
        if (ids.length > 0) refreshAsync(context, ids, null);
    }

    private static void refreshAsync(Context context, int[] ids, BroadcastReceiver.PendingResult pending) {
        EXECUTOR.execute(() -> {
            try {
                String title = "MON CARNET ROUTIER";
                String drive = "—", work = "—", total = "—", km = "—", route = "", fees = "Frais de route : —";
                try {
                    String token = WidgetTokenStore.read(context);
                    if (token == null) {
                        drive = "À associer"; work = "Ouvre le carnet"; total = " "; km = " "; fees = "Frais de route : —";
                    } else {
                        JSONObject request = new JSONObject();
                        request.put("action", "snapshot");
                        request.put("token", token);
                        request.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()));
                        JSONObject result = WidgetApi.post(context, request);
                        if (!result.optBoolean("has_backup", false)) {
                            drive = "Aucune sauvegarde"; work = "en ligne"; total = " "; km = " "; fees = "Frais de route : —";
                        } else {
                            drive = formatMinutes(result.optInt("drive_minutes", 0));
                            work = formatMinutes(result.optInt("work_minutes", 0));
                            total = formatMinutes(result.optInt("total_minutes", 0));
                            km = result.optInt("km", 0) + " km";
                            JSONObject day = result.optJSONObject("day");
                            if (day != null) {
                                String start = day.optString("startCity", "");
                                String startTime = day.optString("departure", "");
                                String end = day.optString("endCity", "");
                                String endTime = day.optString("arrival", "");
                                if (!start.isEmpty() || !startTime.isEmpty()) route = "Départ" + (start.isEmpty() ? "" : " : " + start) + (startTime.isEmpty() ? "" : " à " + startTime);
                                org.json.JSONArray ops = day.optJSONArray("operations");
                                if (ops != null) for (int i = 0; i < ops.length(); i++) {
                                    JSONObject op = ops.optJSONObject(i);
                                    if (op == null) continue;
                                    String type = op.optString("type", "");
                                    String label = "loading".equals(type) ? "Chargement" : "unloading".equals(type) ? "Déchargement" :
                                        "trip".equals(type) ? "Trajet" : "pause".equals(type) ? "Pause / repas" :
                                        "rest".equals(type) ? "Repos / nuitée" : "Attente";
                                    String city = op.optString("city", "");
                                    String time = op.optString("time", "");
                                    String event = label + (city.isEmpty() ? "" : " : " + city) + (time.isEmpty() ? "" : " (" + time + ")");
                                    route += (route.isEmpty() ? "" : "\n") + event;
                                }
                                if (!end.isEmpty() || !endTime.isEmpty()) route += (route.isEmpty() ? "" : "\n") + "Arrivée" + (end.isEmpty() ? "" : " : " + end) + (endTime.isEmpty() ? "" : " à " + endTime);
                                fees = "Frais de route : " + day.optInt("meals", 0) + " repas · " + day.optInt("nights", 0) + " nuitée(s)";
                                if (route.isEmpty()) route = "Aucune étape renseignée aujourd'hui";
                            }
                        }
                    }
                } catch (Exception error) {
                    String message = error.getMessage() == null ? "" : error.getMessage();
                    if (message.toLowerCase(Locale.ROOT).contains("association")) {
                        WidgetTokenStore.clear(context);
                        drive = "Association expirée"; work = "Ouvre le carnet"; total = " "; km = " "; fees = "Frais de route : —";
                    } else {
                        drive = "Hors connexion"; work = "Actualisation impossible"; total = " "; km = " "; fees = "Frais de route : —";
                    }
                }
                AppWidgetManager manager = AppWidgetManager.getInstance(context);
                for (int id : ids) show(context, manager, id, title, drive, work, total, km, fees, route);
            } finally {
                if (pending != null) pending.finish();
            }
        });
    }

    private static String formatMinutes(int minutes) {
        int safe = Math.max(0, minutes);
        return (safe / 60) + " h " + String.format(Locale.FRANCE, "%02d", safe % 60);
    }

    private static void show(Context context, AppWidgetManager manager, int id,
                             String title, String drive, String work, String total, String km, String fees, String route) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.carnet_widget);
        views.setTextViewText(R.id.widget_title, title);
        views.setTextViewText(R.id.widget_drive, drive);
        views.setTextViewText(R.id.widget_work, work);
        views.setTextViewText(R.id.widget_total, total);
        views.setTextViewText(R.id.widget_km, km);
        views.setTextViewText(R.id.widget_fees, fees);
        views.setTextViewText(R.id.widget_route, route.isEmpty() ? "Ajoute ta journée avec le bouton Modifier" : route);

        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch != null) {
            PendingIntent open = PendingIntent.getActivity(context, 100 + id, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag());
            views.setOnClickPendingIntent(R.id.widget_root, open);
        }
        Intent edit = new Intent(context, CarnetWidgetProvider.class).setAction(ACTION_EDIT);
        PendingIntent editPending = PendingIntent.getBroadcast(context, 300 + id, edit,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag());
        views.setOnClickPendingIntent(R.id.widget_edit, editPending);
        Intent refresh = new Intent(context, CarnetWidgetProvider.class).setAction(ACTION_REFRESH);
        PendingIntent refreshPending = PendingIntent.getBroadcast(context, 200 + id, refresh,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag());
        views.setOnClickPendingIntent(R.id.widget_refresh, refreshPending);
        manager.updateAppWidget(id, views);
    }

    private static int immutableFlag() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }



}
