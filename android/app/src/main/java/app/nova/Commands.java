package app.nova;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns spoken text into {action, argument, extra}. Plain Java, so it can be tested anywhere. */
final class Commands {
    static String[] parse(String spoken) {
        String s = spoken.toLowerCase(Locale.ROOT).trim().replaceAll("[.?!,।]+$", "");
        s = s.replaceFirst("^(hey |hello |ok )?nova[, ]*", "").replaceFirst("^(please |can you |could you )+", "");
        Matcher m;
        if (s.matches("(go )?back")) return r("back", "", "");
        if (s.matches("(go )?(to )?home( screen)?")) return r("home", "", "");
        if (s.matches("(show |open )?(my )?notifications")) return r("notifications", "", "");
        if (s.matches("(show |open )?recent apps")) return r("recents", "", "");
        if (s.matches("scroll (up|down)")) return r("scroll", s.substring(7), "");
        if (s.equals("send") || s.equals("send it")) return r("tap", "send", "");
        if ((m = match("(?:tap|click|press)(?: on)? (.+)", s)) != null) return r("tap", m.group(1), "");
        if ((m = match("type (.+)", s)) != null) return r("type", m.group(1), "");
        if ((m = match("(?:turn )?(?:the )?(?:flashlight|torch) (on|off)", s)) != null) return r("torch", m.group(1), "");
        if ((m = match("turn (on|off) (?:the )?(?:flashlight|torch)", s)) != null) return r("torch", m.group(1), "");
        if (s.matches("volume (up|down)")) return r("volume", s.substring(7), "");
        if (s.matches(".*battery.*")) return r("battery", "", "");
        if ((m = match("(?:search|google)(?: for)? (.+)", s)) != null) return r("search", m.group(1), "");
        if ((m = match("(?:send (?:a )?)?whatsapp(?: message)?(?: to)? (.+?)(?: (?:saying|that) (.+))?", s)) != null)
            return r("whatsapp", m.group(1), m.group(2) == null ? "" : m.group(2));
        if ((m = match("(?:send (?:a )?message to|message|text|sms) (.+?)", s)) != null && !s.matches(".* (saying|that) .*"))
            return r("sms", m.group(1), "");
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
