package app.nova;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import org.json.JSONArray;
import org.json.JSONObject;

/** Asks Google's Gemini API with the owner's own key. Call from a background thread. */
final class Ai {
    private static final String URL_TEXT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent";

    static String ask(String key, String prompt) throws Exception {
        JSONObject body = new JSONObject().put("contents", new JSONArray().put(
                new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
        HttpURLConnection http = (HttpURLConnection) new URL(URL_TEXT).openConnection();
        http.setConnectTimeout(15000);
        http.setReadTimeout(60000);
        http.setDoOutput(true);
        http.setRequestProperty("Content-Type", "application/json");
        http.setRequestProperty("x-goog-api-key", key);
        try (OutputStream out = http.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = http.getResponseCode();
        if (code != 200) throw new IllegalStateException("AI error " + code);
        try (InputStream in = http.getInputStream(); Scanner text = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            JSONArray parts = new JSONObject(text.next()).getJSONArray("candidates")
                    .getJSONObject(0).getJSONObject("content").getJSONArray("parts");
            StringBuilder answer = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) answer.append(parts.getJSONObject(i).optString("text"));
            return answer.toString().replaceAll("[*#`]", "").trim();
        }
    }
}
