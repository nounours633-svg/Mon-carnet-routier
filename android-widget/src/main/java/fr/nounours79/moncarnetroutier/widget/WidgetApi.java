package fr.nounours79.moncarnetroutier.widget;

import android.content.Context;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class WidgetApi {
    private static final String ENDPOINT = "https://rkvyykgnohsoqnurzkvn.supabase.co/functions/v1/widget-api";
    private static final String PUBLISHABLE_KEY = "sb_publishable_ITWXlEN1xzyzNyiuPnFbQw_4zcRlrE2";

    private WidgetApi() {}

    static JSONObject post(Context context, JSONObject body) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("apikey", PUBLISHABLE_KEY);
            connection.setRequestProperty("Cache-Control", "no-store");
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            if (stream != null) {
                try (InputStream input = stream) {
                    byte[] chunk = new byte[2048];
                    int count;
                    while ((count = input.read(chunk)) != -1) buffer.write(chunk, 0, count);
                }
            }
            JSONObject response = new JSONObject(buffer.toString("UTF-8"));
            if (status < 200 || status >= 300) {
                throw new Exception(response.optString("error", "Service widget indisponible."));
            }
            return response;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
