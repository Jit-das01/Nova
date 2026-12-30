package app.nova;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns spoken text into {action, argument, extra}. Plain Java, so it can be tested anywhere. */
final class Commands {
    static String[] parse(String spoken) {
        String s = Indic.digits(Indic.nfc(spoken)).toLowerCase(Locale.ROOT).trim().replaceAll("[.?!,।]+$", "");
        s = s.replaceFirst("^(hey |hello |ok )?nova[, ]*", "").replaceFirst("^(please |can you |could you )+", "");
        Matcher m;
        if (s.matches("(?:(?:speak|talk)(?: to me)?(?: in)?|switch to|change (?:the )?language to) (english|hindi|bengali|bangla)")
                || s.matches("(इंग्लिश|अंग्रेज़ी|अंग्रेजी|हिंदी|हिन्दी|बंगाली|बांग्ला)( में)?( बोलो| बात करो)?")
                || s.matches("(ইংরেজি|ইংলিশ|হিন্দি|বাংলা)(তে| তে|য়| য়)?( বলো| কথা বলো)?")) {
            String code = s.matches(".*(hindi|हिंदी|हिन्दी|হিন্দি).*") ? "hi-IN"
                    : s.matches(".*(bengali|bangla|बंगाली|बांग्ला|বাংলা).*") ? "bn-IN" : "en-IN";
            return r("language", code, "");
        }
        if (s.matches(".*[\\u0900-\\u09ff].*")) {
            String[] local = Indic.parse(s);
            if (local != null) return local;
        }
        if (s.matches("good morning|start my day")) return r("routine", "", "");
        if (s.matches(".*\\b(weather|temperature|rain)\\b.*")) {
            m = Pattern.compile("\\bin ([a-z][a-z ]*?)(?: today| tomorrow| now)?$").matcher(s);
            return r("weather", m.find() ? m.group(1) : "", s.contains("tomorrow") ? "tomorrow" : "");
        }
        if (s.matches(".*\\b(news|headlines)\\b.*") && !s.startsWith("search")) return r("news", "", "");
        if ((m = match("remind me (?:at )?(\\d{1,2})(?:[: ](\\d{2}))? ?(a\\.?m\\.?|p\\.?m\\.?)? (?:to )?(.+)", s)) != null) {
            int hour = Integer.parseInt(m.group(1));
            int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (m.group(3) != null) hour = hour % 12 + (m.group(3).startsWith("p") ? 12 : 0);
            if (hour < 24 && minute < 60) return r("alarm", "" + hour, minute + " " + m.group(4));
        }
        if ((m = match("(?:turn )?(?:the )?(?:flashlight|torch) (on|off)", s)) != null) return r("torch", m.group(1), "");
        if ((m = match("turn (on|off) (?:the )?(?:flashlight|torch)", s)) != null) return r("torch", m.group(1), "");
        if (s.matches("volume (up|down)")) return r("volume", s.substring(7), "");
        if (s.matches(".*battery.*")) return r("battery", "", "");
        if ((m = match("(?:do (?:a )?)?(?:google search|search google|search|google)(?: on google)?(?: for| about)? (.+?)(?: on google)?", s)) != null)
            return r("search", m.group(1), "");
        if ((m = match("play (.+?)(?: on youtube)?", s)) != null) return r("play", m.group(1), "");
        if ((m = match("(?:send (?:a )?)?whatsapp(?: message)?(?: to)? (.+?)(?: (?:saying|that) (.+))?", s)) != null)
            return r("whatsapp", m.group(1), m.group(2) == null ? "" : m.group(2));
        if ((m = match("(?:send (?:a )?message to|message|text|sms) (.+?)", s)) != null && !s.matches(".* (saying|that) .*"))
            return r("sms", m.group(1), "");
        if ((m = match("(?:write|type|post) (.+) (?:on|in) (instagram|snapchat|telegram|facebook|linkedin|twitter|whatsapp)", s)) != null)
            return r("share", m.group(2), m.group(1));
        if ((m = match("(?:write|draft) (?:an? )?(?:e-?mail|mail) (.+)", s)) != null) return r("compose", m.group(1), "");
        if ((m = match("(?:call|phone) (.+)", s)) != null) return r("call", m.group(1), "");
        if ((m = match("(?:send (?:a )?)?(?:message|text|sms)(?: to)? (.+?) (?:saying|that) (.+)", s)) != null) return r("sms", m.group(1), m.group(2));
        if ((m = match("(?:send (?:an? )?)?(?:e-?mail|mail)(?: to)? (.+?) (?:saying|that) (.+)", s)) != null) return r("mail", m.group(1), m.group(2));
        if ((m = match("(?:set |wake me up )?(?:an? )?(?:alarm )?(?:for |at )(\\d{1,2})(?:[: ](\\d{2}))? ?(a\\.?m\\.?|p\\.?m\\.?)?", s)) != null
                && (s.contains("alarm") || s.startsWith("wake"))) {
            int hour = Integer.parseInt(m.group(1));
            int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (m.group(3) != null) hour = hour % 12 + (m.group(3).startsWith("p") ? 12 : 0);
            if (hour < 24 && minute < 60) return r("alarm", "" + hour, "" + minute);
        }
        if ((m = match("(?:set |start )?(?:a )?timer (?:for )?(\\d{1,4}) (second|minute|hour)s?", s)) != null) {
            int unit = m.group(2).equals("hour") ? 3600 : m.group(2).equals("minute") ? 60 : 1;
            return r("timer", "" + Integer.parseInt(m.group(1)) * unit, "");
        }
        if (s.matches(".*(my calendar|my schedule|events today).*")) return r("calendar", "", "");
        if ((m = match("(?:open|launch) (.+)", s)) != null) return r("open", m.group(1), "");
        if (s.matches("(what('s| is)? )?(the )?(current )?time( is it)?( right)?( now)?") || s.matches(".*(समय|टाइम|कितने बजे|সময়|কটা বাজে).*")) return r("time", "", "");
        if (s.matches("(what('s| is)? )?(the |today's )?(date|day)( is it)?( today)?") || s.matches(".*(तारीख|তারিখ).*")) return r("date", "", "");
        return r("unknown", s, "");
    }

    private static Matcher match(String regex, String s) {
        Matcher m = Pattern.compile(regex).matcher(s);
        return m.matches() ? m : null;
    }

    private static String[] r(String a, String b, String c) {
        return new String[] {a, b, c};
    }
}
