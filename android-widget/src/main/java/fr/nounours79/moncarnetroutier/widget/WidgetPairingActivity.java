package fr.nounours79.moncarnetroutier.widget;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WidgetPairingActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView message;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        message = new TextView(this);
        message.setTextColor(0xFF10243A);
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        message.setPadding(28, 28, 28, 28);
        message.setText("Association sécurisée du widget…");
        setContentView(message);

        String code = getIntent() != null && getIntent().getData() != null
                ? getIntent().getData().getQueryParameter("code") : null;
        if (code == null || code.length() < 40) {
            finishWithMessage("Code manquant. Retourne dans Mon Carnet Routier et recommence.");
            return;
        }

        executor.execute(() -> {
            try {
                JSONObject request = new JSONObject();
                request.put("action", "redeem");
                request.put("code", code);
                JSONObject response = WidgetApi.post(this, request);
                String token = response.getString("token");
                WidgetTokenStore.save(this, token);
                runOnUiThread(() -> {
                    message.setText("Widget associé à ton compte. Les heures et kilomètres du jour vont apparaître.");
                    CarnetWidgetProvider.refreshAll(this);
                    message.postDelayed(() -> {
                        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
                        if (launch != null) startActivity(launch);
                        finish();
                    }, 1400);
                });
            } catch (Exception error) {
                finishWithMessage(error.getMessage() == null
                        ? "Association impossible. Réessaie depuis l'application."
                        : error.getMessage());
            }
        });
    }

    private void finishWithMessage(String text) {
        runOnUiThread(() -> {
            if (message != null) message.setText(text);
        });
    }

    @Override protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
