package app.nova;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Live weather (Open-Meteo) and headlines (Google News). No keys needed. Call from a background thread. */
final class Info {
    private static String get(String address) throws Exception {
        HttpURLConnection http = (HttpURLConnection) new URL(address).openConnection();
        http.setConnectTimeout(10000);
        http.setReadTimeout(15000);
        if (http.getResponseCode() != 200) throw new IllegalStateException("Server code " + http.getResponseCode());
        try (InputStream in = http.getInputStream(); Scanner text = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            return text.hasNext() ? text.next() : "";
        }
    }

    static String weather(String city, boolean tomorrow, String lang) throws Exception {
        JSONObject found = new JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=1&name="
                + URLEncoder.encode(city, "UTF-8")));
        if (!found.has("results")) return pick(lang, "I could not find " + city, city + " नहीं मिला", city + " খুঁজে পাইনি");
        JSONObject place = found.getJSONArray("results").getJSONObject(0);
        JSONObject data = new JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=" + place.getDouble("latitude")
                + "&longitude=" + place.getDouble("longitude")
                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m"
                + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2"));
        JSONObject daily = data.getJSONObject("daily");
        int day = tomorrow ? 1 : 0;
        long high = Math.round(daily.getJSONArray("temperature_2m_max").getDouble(day));
        long low = Math.round(daily.getJSONArray("temperature_2m_min").getDouble(day));
        int rain = daily.getJSONArray("precipitation_probability_max").optInt(day);
        String where = place.getString("name");
        if (tomorrow) return pick(lang,
                String.format(Locale.US, "Tomorrow in %s: high %d, low %d degrees, rain chance %d percent.", where, high, low, rain),
                String.format(Locale.US, "कल %s में अधिकतम %d, न्यूनतम %d डिग्री, बारिश की संभावना %d प्रतिशत।", where, high, low, rain),
                String.format(Locale.US, "কাল %s-এ সর্বোচ্চ %d, সর্বনিম্ন %d ডিগ্রি, বৃষ্টির সম্ভাবনা %d শতাংশ।", where, high, low, rain));
        JSONObject now = data.getJSONObject("current");
        long temp = Math.round(now.getDouble("temperature_2m"));
        long feels = Math.round(now.getDouble("apparent_temperature"));
        int humid = now.getInt("relative_humidity_2m");
        return pick(lang,
                String.format(Locale.US, "%s is %d degrees, feels like %d, humidity %d percent. High %d, low %d, rain chance %d percent.", where, temp, feels, humid, high, low, rain),
                String.format(Locale.US, "%s में अभी %d डिग्री है, महसूस %d जैसा, नमी %d प्रतिशत। अधिकतम %d, न्यूनतम %d, बारिश की संभावना %d प्रतिशत।", where, temp, feels, humid, high, low, rain),
                String.format(Locale.US, "%s-এ এখন %d ডিগ্রি, অনুভূত %d, আর্দ্রতা %d শতাংশ। সর্বোচ্চ %d, সর্বনিম্ন %d, বৃষ্টির সম্ভাবনা %d শতাংশ।", where, temp, feels, humid, high, low, rain));
    }

    static String news(String lang) throws Exception {
        String code = lang.substring(0, 2);
        String feed = get("https://news.google.com/rss?gl=IN&hl=" + (code.equals("en") ? "en-IN" : code) + "&ceid=IN:" + code);
        Matcher m = Pattern.compile("<item>.*?<title>(.*?)</title>", Pattern.DOTALL).matcher(feed);
        StringBuilder top = new StringBuilder();
        for (int i = 0; i < 3 && m.find(); i++) {
            String title = m.group(1).replaceAll(" - [^-]*$", "").replace("&quot;", "\"").replace("&#39;", "'")
                    .replace("&apos;", "'").replace("&amp;", "&");
            top.append(title).append(". ");
        }
        if (top.length() == 0) throw new IllegalStateException("No headlines found");
        return pick(lang, "Top headlines. ", "मुख्य समाचार। ", "প্রধান খবর। ") + top;
    }

    static String pick(String lang, String en, String hi, String bn) {
        return lang.startsWith("hi") ? hi : lang.startsWith("bn") ? bn : en;
    }
}
