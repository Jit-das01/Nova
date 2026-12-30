package app.nova;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import org.json.JSONObject;

/** Asks Nova's own backend, which holds the AI key. Call from a background thread. */
final class Ai {
    private static final String BACKEND = "https://nova-static-umber.vercel.app/api/ask";

    static String ask(String prompt) throws Exception {
        HttpURLConnection http = (HttpURLConnection) new URL(BACKEND).openConnection();
        http.setConnectTimeout(15000);
        http.setReadTimeout(60000);
        http.setDoOutput(true);
        http.setRequestProperty("Content-Type", "application/json");
        try (OutputStream out = http.getOutputStream()) {
            out.write(new JSONObject().put("prompt", prompt).toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = http.getResponseCode();
        InputStream stream = code == 200 ? http.getInputStream() : http.getErrorStream();
        String body = "";
        if (stream != null) {
            try (Scanner text = new Scanner(stream, "UTF-8").useDelimiter("\\A")) {
                if (text.hasNext()) body = text.next();
            }
        }
        if (code != 200) {
            String reason = "server code " + code;
            try { reason = new JSONObject(body).optString("error", reason); } catch (Exception ignored) { }
            throw new IllegalStateException(reason);
        }
        return new JSONObject(body).getString("answer");
    }
}
