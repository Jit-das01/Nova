package app.nova;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hindi and Bengali commands. Returns null when nothing matches. Plain Java, so it can be tested anywhere. */
final class Indic {
    static String nfc(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC);
    }

    /** Turns Devanagari and Bengali digits into 0-9. */
    static String digits(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '\u0966' && c <= '\u096F') out.append((char) ('0' + c - '\u0966'));
            else if (c >= '\u09E6' && c <= '\u09EF') out.append((char) ('0' + c - '\u09E6'));
            else out.append(c);
        }
        return out.toString();
    }

    private static boolean has(String s, String words) {
        return Pattern.compile(nfc(words)).matcher(s).find();
    }

    private static Matcher match(String regex, String s) {
        Matcher m = Pattern.compile(nfc(regex)).matcher(s);
        return m.matches() ? m : null;
    }

    private static String[] r(String a, String b, String c) {
        return new String[] {a, b, c};
    }

    static String[] parse(String s) {
        Matcher m;
        boolean off = has(s, "बंद|বন্ধ|নিভ");
        if (has(s, "टॉर्च|टार्च|फ्लैशलाइट|টর্চ|ফ্ল্যাশলাইট")) return r("torch", off ? "off" : "on", "");
        if (has(s, "आवाज़|आवाज|वॉल्यूम|আওয়াজ|ভলিউম|সাউন্ড"))
            return r("volume", has(s, "कम|घटा|कमाओ|কমা") ? "down" : "up", "");
        if (has(s, "बैटरी|ব্যাটারি")) return r("battery", "", "");
        if (has(s, "सुप्रभात|गुड मॉर्निंग|শুভ সকাল|গুড মর্নিং|সুপ্রভাত")) return r("routine", "", "");
        if (has(s, "मौसम|तापमान|बारिश|আবহাওয়া|তাপমাত্রা|বৃষ্টি"))
            return r("weather", "", has(s, "कल|কাল|আগামীকাল") ? "tomorrow" : "");
        if (has(s, "समाचार|खबर|ख़बर|न्यूज़|न्यूज|খবর|সংবাদ|নিউজ")) return r("news", "", "");

        if (has(s, "टाइमर|টাইমার") && (m = Pattern.compile("(\\d{1,4})").matcher(s)).find()) {
            int unit = has(s, "घंट|ঘণ্টা|ঘন্টা") ? 3600 : has(s, "सेकंड|सेकेंड|সেকেন্ড") ? 1 : 60;
            return r("timer", "" + Integer.parseInt(m.group(1)) * unit, "");
        }
        if (has(s, "अलार्म|অ্যালার্ম|এলার্ম") && (m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?").matcher(s)).find()) {
            int hour = Integer.parseInt(m.group(1));
            int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (has(s, "शाम|रात|दोपहर|সন্ধ্যা|রাত|বিকেল|বিকাল|দুপুর") && hour < 12) hour += 12;
            if (hour < 24 && minute < 60) return r("alarm", "" + hour, "" + minute);
        }
        if (has(s, "समय|टाइम|कितने बजे|সময়|কটা বাজে|কয়টা বাজে")) return r("time", "", "");
        if (has(s, "तारीख|तारीख़|आज कौन सा दिन|তারিখ|আজ কি বার|আজ কী বার")) return r("date", "", "");
        if (has(s, "कैलेंडर|ক্যালেন্ডার")) return r("calendar", "", "");

        if ((m = match("(.+?) को (?:कॉल|फोन|फ़ोन)(?: करो| कर दो| करें| लगाओ)?", s)) != null) return r("call", m.group(1), "");
        if ((m = match("(.+?)(?: কে|কে) (?:কল|ফোন)(?: করো| কর| করুন| করে দাও| দাও)?", s)) != null) return r("call", m.group(1), "");
        if ((m = match("(.+?) (?:खोलो|खोल दो|खोलें|चालू करो|খোলো|খুলে দাও|খুলুন|চালু করো)", s)) != null)
            return r("open", app(m.group(1)), "");
        if ((m = match("(.+?) (?:चलाओ|बजाओ|চালাও|বাজাও)", s)) != null) return r("play", m.group(1), "");
        if ((m = match("(.+?) (?:सर्च करो|खोजो|সার্চ করো|খোঁজো)", s)) != null) return r("search", m.group(1), "");
        return null;
    }

    private static final String[][] APPS = {
        {"व्हाट्सएप|व्हाट्सऐप|वाट्सएप|হোয়াটসঅ্যাপ", "whatsapp"}, {"यूट्यूब|ইউটিউব", "youtube"},
        {"गूगल|গুগল", "google"}, {"फेसबुक|ফেসবুক", "facebook"}, {"इंस्टाग्राम|ইনস্টাগ্রাম", "instagram"},
        {"कैमरा|ক্যামেরা", "camera"}, {"जीमेल|জিমেইল", "gmail"}, {"मैप|ম্যাপ", "maps"},
        {"सेटिंग|সেটিং", "settings"}, {"कैलकुलेटर|ক্যালকুলেটর", "calculator"}, {"टेलीग्राम|টেলিগ্রাম", "telegram"}};

    private static String app(String spoken) {
        for (String[] pair : APPS) if (has(spoken, pair[0])) return pair[1];
        return spoken;
    }
}
