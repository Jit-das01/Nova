package app.nova;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.SpeakerModel;
import org.json.JSONObject;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

/** Waits for "Nova" offline, then uses the phone's speech recogniser for one command. */
public class NovaService extends Service {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Model model;
    private Recognizer wake;
    private SpeechService wakeService;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private String lang = "en-IN";
    private Runnable pending;      // action waiting for "yes"
    private Runnable afterSpeech;  // what to do when Nova stops talking
    private boolean loading;
    private SpeakerModel speaker;
    private VoiceMatch voice;
    private boolean enrolling;
    private int silent;             // silent rounds since the last command
    private boolean offline;        // use the on-device recogniser if Google speech fails
    private boolean followUp;       // awake: no wake word needed
    private String[] draft;        // message waiting for its words: {kind, name}

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lang = getSharedPreferences("nova", MODE_PRIVATE).getString("lang", "en-IN");
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("nova", "Nova", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "nova").setContentTitle("Nova is listening")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).build());
        if (tts == null) {
            tts = new TextToSpeech(this, status -> { });
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { main.post(NovaService.this::next); }
                @Override public void onError(String id) { main.post(NovaService.this::next); }
            });
        }
        if (voice == null) voice = new VoiceMatch(this);
        if (intent != null && intent.getBooleanExtra("enroll", false)) {
            enrolling = true;
            voice = new VoiceMatch(this);
            if (model != null) say("Say Hello Nova five times, pausing after each.", this::waitForWakeWord);
        }
        if (intent != null && intent.getBooleanExtra("talk", false) && model != null) {
            silent = 0;
            stopListening();
            listenForCommand();
        }
        if (model == null && !loading) {
            loading = true;
            StorageService.unpack(this, "model-en-us", "model",
                    loaded -> {
                        model = loaded;
                        new Thread(() -> {
                            try {
                                SpeakerModel loadedSpeaker = new SpeakerModel(StorageService.sync(this, "model-spk", "spk"));
                                main.post(() -> { speaker = loadedSpeaker; begin(); });
                            } catch (Exception e) {
                                main.post(this::begin);
                            }
                        }).start();
                    },
                    error -> stopSelf());
        }
        return START_NOT_STICKY;
    }

    private void begin() {
        if (enrolling) say("Say Hello Nova five times, pausing after each.", this::waitForWakeWord);
        else waitForWakeWord();
    }

    private void wakeUp() {
        stopListening();
        say(greeting(), this::listenForCommand);
    }

    /** Called with a finished "nova" phrase when learning or checking the owner's voice. */
    private boolean checkVoice(String json) {
        try {
            JSONObject result = new JSONObject(json);
            double[] sample = VoiceMatch.vector(result);
            if (sample == null) { note("I could not judge the voice. Say Hello Nova clearly."); return false; }
            if (enrolling) {
                int left = voice.add(sample);
                if (left > 0) { note("Got it. " + left + " more."); return false; }
                enrolling = false;
                main.post(() -> say("I have learned your voice.", this::waitForWakeWord));
                return true;
            }
            double score = voice.score(sample);
            note(String.format(Locale.US, "Voice match %.2f, needs %.2f", score, voice.limit()));
            if (score < voice.limit()) return false;
            main.post(this::wakeUp);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void waitForWakeWord() {
        stopListening();
        followUp = false;
        silent = 0;
        try {
            wake = new Recognizer(model, 16000.0f, "[\"nova\", \"hey nova\", \"[unk]\"]");
            if (speaker != null) wake.setSpeakerModel(speaker);
            // Fail closed: once a voice is saved, only a matching voice can wake Nova.
            final boolean needsVoice = enrolling || voice.enrolled();
            wakeService = new SpeechService(wake, 16000.0f);
            wakeService.startListening(new org.vosk.android.RecognitionListener() {
                private boolean woke;
                private void check(String json) {
                    if (woke || !json.contains("nova")) return;
                    woke = true;
                    main.post(NovaService.this::wakeUp);
                }
                @Override public void onPartialResult(String json) { if (!needsVoice) check(json); }
                @Override public void onResult(String json) {
                    if (!needsVoice) check(json);
                    else if (!woke && json.contains("nova")) woke = checkVoice(json);
                }
                @Override public void onFinalResult(String json) { }
                @Override public void onError(Exception e) { main.postDelayed(NovaService.this::waitForWakeWord, 2000); }
                @Override public void onTimeout() { }
            });
        } catch (Exception e) {
            main.postDelayed(this::waitForWakeWord, 2000);
        }
    }

    private void stopListening() {
        if (wakeService != null) { wakeService.stop(); wakeService.shutdown(); wakeService = null; }
        if (wake != null) { wake.close(); wake = null; }
        if (recognizer != null) { recognizer.destroy(); recognizer = null; }
    }

    private void listenForCommand() {
        if (offline || !SpeechRecognizer.isRecognitionAvailable(this)) { listenOffline(); return; }
        note("Listening...");
        final SpeechRecognizer current = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer = current;
        current.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle results) {
                if (current != recognizer) return;
                ArrayList<String> words = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (words == null || words.isEmpty()) { note("Heard nothing"); waitForWakeWord(); }
                else handle(words.get(0));
            }
            @Override public void onError(int code) {
                if (current != recognizer) return;
                if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    if (++silent < 3) { listenForCommand(); return; }
                    note("Going to sleep. Say Hello Nova.");
                    pending = null;
                    draft = null;
                    waitForWakeWord();
                } else {
                    note("Google speech failed (code " + code + "). Using offline listening.");
                    offline = true;
                    stopListening();
                    main.postDelayed(NovaService.this::listenOffline, 300);
                }
            }
            @Override public void onReadyForSpeech(Bundle b) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) { }
            @Override public void onEvent(int type, Bundle b) { }
        });
        current.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang));
    }

    /** English-only backup that runs entirely on the phone. */
    private void listenOffline() {
        stopListening();
        note("Listening offline...");
        try {
            wake = new Recognizer(model, 16000.0f);
            wakeService = new SpeechService(wake, 16000.0f);
            wakeService.startListening(new org.vosk.android.RecognitionListener() {
                private boolean done;
                @Override public void onPartialResult(String json) { }
                @Override public void onResult(String json) {
                    String words = "";
                    try { words = new JSONObject(json).optString("text"); } catch (Exception ignored) { }
                    if (done || words.isEmpty()) return;
                    done = true;
                    final String spoken = words;
                    main.post(() -> { stopListening(); handle(spoken); });
                }
                @Override public void onFinalResult(String json) { }
                @Override public void onError(Exception e) { main.post(NovaService.this::waitForWakeWord); }
                @Override public void onTimeout() { if (!done) main.post(NovaService.this::waitForWakeWord); }
            }, 8000);
        } catch (Exception e) {
            note("Microphone problem: " + e.getMessage());
            main.postDelayed(this::waitForWakeWord, 1000);
        }
    }

    private String greeting() {
        String name = getSharedPreferences("nova", MODE_PRIVATE).getString("name", "").trim();
        String hello = t("Hello", "नमस्ते", "নমস্কার");
        return name.isEmpty() || Math.random() < 0.6 ? hello + " " + t("sir", "सर", "স্যার") : hello + " " + name;
    }

    /** Shows what Nova heard and said, to make problems easy to see. */
    private void note(String text) {
        android.content.SharedPreferences log = getSharedPreferences("log", MODE_PRIVATE);
        String lines = new SimpleDateFormat("HH:mm:ss ", Locale.US).format(new Date()) + text + "\n" + log.getString("lines", "");
        String[] parts = lines.split("\n");
        log.edit().putString("lines", String.join("\n", java.util.Arrays.copyOf(parts, Math.min(parts.length, 8)))).apply();
        getSystemService(NotificationManager.class).notify(1, new Notification.Builder(this, "nova")
                .setContentTitle("Nova").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).build());
    }

    private void say(String text, Runnable then) {
        note(text);
        stopListening();
        afterSpeech = then;
        tts.setLanguage(Locale.forLanguageTag(lang));
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nova") != TextToSpeech.SUCCESS) main.postDelayed(this::next, 500);
    }

    private void next() {
        Runnable then = afterSpeech;
        afterSpeech = null;
        if (then != null) then.run();
    }

    private void reply(String text) {
        followUp = true;
        say(text, this::listenForCommand);
    }

    private void confirm(String question, Runnable action) {
        pending = action;
        say(question + t(" Say yes or no.", " हाँ या ना बोलिए।", " হ্যাঁ বা না বলুন।"), this::listenForCommand);
    }

    private void handle(String spoken) {
        if (pending != null) {
            Runnable action = pending;
            pending = null;
            if (spoken.toLowerCase(Locale.ROOT).matches("(yes.*|haan.*|हाँ.*|हां.*|जी.*|হ্যাঁ.*|হ্যা.*)")) action.run();
            else reply(cancelled());
            return;
        }
        if (spoken.toLowerCase(Locale.ROOT).matches("(stop|stop listening|go to sleep|bye|goodbye|thank you|thanks|बंद करो|धन्यवाद|रुको|থামো|ধন্যবাদ|বন্ধ করো)( nova)?")) {
            draft = null;
            say(t("Okay", "ठीक है", "আচ্ছা"), this::waitForWakeWord);
            return;
        }
        note("Heard: " + spoken);
        silent = 0;
        String[] c;
        if (draft != null) {
            c = new String[] {draft[0], draft[1], spoken};
            draft = null;
            if (spoken.matches("(?i)cancel|रद्द करो|बातिल|বাতিল করো|বাতিল|रद्द")) { reply(cancelled()); return; }
        } else {
            c = Commands.parse(spoken);
        }
        if ((c[0].equals("sms") || c[0].equals("whatsapp")) && c[2].isEmpty()) {
            draft = new String[] {c[0], c[1]};
            say(t("What should I say?", "क्या लिखूँ?", "কী লিখব?"), this::listenForCommand);
            return;
        }
        try {
            switch (c[0]) {
                case "time": reply(new SimpleDateFormat("h:mm a", Locale.forLanguageTag(lang)).format(new Date())); break;
                case "date": reply(new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.forLanguageTag(lang)).format(new Date())); break;
                case "call": {
                    String name = c[1];
                    String number = lookup(Phone.CONTENT_URI, Phone.DISPLAY_NAME, Phone.NUMBER, name);
                    if (number == null && !lang.startsWith("en") && android.os.Build.VERSION.SDK_INT >= 29) {
                        name = latin(name);
                        number = lookup(Phone.CONTENT_URI, Phone.DISPLAY_NAME, Phone.NUMBER, name);
                    }
                    final String dial = number, who = name;
                    if (dial == null) reply(t("I could not find " + who, who + " नहीं मिला", who + " খুঁজে পাইনি"));
                    else confirm(t("Call " + who + "?", who + " को कॉल करूँ?", who + "-কে কল করব?"), () -> {
                        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) { reply("Allow phone permission first"); return; }
                        getSystemService(android.telecom.TelecomManager.class).placeCall(Uri.fromParts("tel", dial, null), new Bundle());
                        waitForWakeWord();
                    });
                    break;
                }
                case "sms": {
                    String number = lookup(Phone.CONTENT_URI, Phone.DISPLAY_NAME, Phone.NUMBER, c[1]);
                    if (number == null) reply("I could not find " + c[1]);
                    else open(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", c[2]), "Your message is ready. Press send.");
                    break;
                }
                case "mail": {
                    String address = lookup(Email.CONTENT_URI, Email.DISPLAY_NAME_PRIMARY, Email.ADDRESS, c[1]);
                    if (address == null) reply("I could not find an email for " + c[1]);
                    else open(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, new String[] {address})
                            .putExtra(Intent.EXTRA_TEXT, c[2]), "Your email is ready. Press send.");
                    break;
                }
                case "whatsapp": {
                    String number = lookup(Phone.CONTENT_URI, Phone.DISPLAY_NAME, Phone.NUMBER, c[1]);
                    if (number == null) { reply("I could not find " + c[1]); break; }
                    String digits = number.replaceAll("[^0-9]", "");
                    if (digits.length() == 11 && digits.startsWith("0")) digits = digits.substring(1);
                    if (digits.length() == 10) digits = "91" + digits; // Indian number saved without code
                    open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits + "?text=" + Uri.encode(c[2])))
                            .setPackage("com.whatsapp"), "Your message is ready. Press send.");
                    break;
                }
                case "torch": {
                    android.hardware.camera2.CameraManager camera = getSystemService(android.hardware.camera2.CameraManager.class);
                    for (String id : camera.getCameraIdList()) {
                        if (Boolean.TRUE.equals(camera.getCameraCharacteristics(id)
                                .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                            camera.setTorchMode(id, c[1].equals("on"));
                            break;
                        }
                    }
                    reply(t("Done", "हो गया", "হয়ে গেছে"));
                    break;
                }
                case "volume":
                    getSystemService(android.media.AudioManager.class).adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                            c[1].equals("up") ? android.media.AudioManager.ADJUST_RAISE : android.media.AudioManager.ADJUST_LOWER,
                            android.media.AudioManager.FLAG_SHOW_UI);
                    reply(t("Done", "हो गया", "হয়ে গেছে"));
                    break;
                case "battery":
                    int level = getSystemService(android.os.BatteryManager.class)
                            .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
                    reply(t("Battery is at " + level + " percent", "बैटरी " + level + " प्रतिशत है", "ব্যাটারি " + level + " শতাংশ"));
                    break;
                case "play":
                    open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(c[1]))),
                            "Here is " + c[1] + " on YouTube");
                    break;
                case "search":
                    open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(c[1]))), "Searching");
                    break;
                case "share": {
                    String app = c[1].equals("instagram") ? "com.instagram.android" : c[1].equals("snapchat") ? "com.snapchat.android"
                            : c[1].equals("telegram") ? "org.telegram.messenger" : c[1].equals("facebook") ? "com.facebook.katana"
                            : c[1].equals("linkedin") ? "com.linkedin.android" : c[1].equals("twitter") ? "com.twitter.android" : "com.whatsapp";
                    open(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, c[2]).setPackage(app),
                            "Choose who to send it to");
                    break;
                }
                case "compose":
                    askAi("Write a short email " + c[1] + ". Give only the email body.", true);
                    break;
                case "alarm": {
                    String[] parts = c[2].split(" ", 2); // minutes, then an optional reminder note
                    Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(c[1]))
                            .putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(parts[0])).putExtra(AlarmClock.EXTRA_SKIP_UI, true);
                    if (parts.length > 1) alarm.putExtra(AlarmClock.EXTRA_MESSAGE, parts[1]);
                    open(alarm, t("Setting your alarm", "अलार्म लगा रही हूँ", "অ্যালার্ম দিচ্ছি"));
                    break;
                }
                case "timer":
                    open(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Integer.parseInt(c[1]))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true), t("Starting your timer", "टाइमर शुरू कर रही हूँ", "টাইমার চালু করছি"));
                    break;
                case "calendar": reply(today()); break;
                case "open": openApp(c[1]); break;
                case "language": {
                    lang = c[1];
                    getSharedPreferences("nova", MODE_PRIVATE).edit().putString("lang", lang).apply();
                    reply(t("Okay, I will speak English", "ठीक है, अब मैं हिंदी में बोलूँगी", "ঠিক আছে, এখন আমি বাংলায় বলব"));
                    break;
                }
                case "weather": {
                    String city = c[1].isEmpty() ? city() : c[1];
                    boolean tomorrow = c[2].equals("tomorrow");
                    fetch(() -> Info.weather(city, tomorrow, lang));
                    break;
                }
                case "news": fetch(() -> Info.news(lang)); break;
                case "routine": {
                    Date now = new Date();
                    Locale here = Locale.forLanguageTag(lang);
                    String intro = t("Good morning. It is ", "सुप्रभात। अभी ", "শুভ সকাল। এখন ")
                            + new SimpleDateFormat("h:mm a, EEEE d MMMM. ", here).format(now) + today() + " ";
                    String city = city();
                    fetch(() -> {
                        StringBuilder brief = new StringBuilder(intro);
                        try { brief.append(Info.weather(city, false, lang)).append(' '); } catch (Exception e) { brief.append("Weather is unavailable. "); }
                        try { brief.append(Info.news(lang)); } catch (Exception e) { brief.append("News is unavailable."); }
                        return brief.toString();
                    });
                    break;
                }
                default:
                    // After a follow-up, only answer things that sound like a request.
                    if (!followUp || !lang.startsWith("en") || c[1].matches("(what|who|why|how|where|when|which|tell|explain|write|give|is|can|ask) .*"))
                        askAi(c[1], false);
                    else waitForWakeWord();
            }
        } catch (Exception e) {
            reply("I could not do that. Please check my permissions.");
        }
    }

    private void open(Intent intent, String message) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (android.provider.Settings.canDrawOverlays(this)) {
            startActivity(intent);
            reply(message);
            return;
        }
        // Android blocks opening from the background without that permission, so offer one tap.
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("open", "Nova actions", NotificationManager.IMPORTANCE_HIGH));
        android.app.PendingIntent tap = android.app.PendingIntent.getActivity(this, 3, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
        manager.notify(3, new Notification.Builder(this, "open").setContentTitle("Tap to continue").setContentText(message)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(tap).setAutoCancel(true).build());
        reply("Tap the notification to continue");
    }

    private void askAi(String prompt, boolean asEmail) {
        stopListening();
        new Thread(() -> {
            try {
                String answer = Ai.ask(asEmail ? prompt : "Answer in under 60 words for speech, in " + t("English", "Hindi", "Bengali") + ". " + prompt);
                main.post(() -> {
                    if (asEmail) open(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_TEXT, answer),
                            "Your email is drafted. Check it and press send.");
                    else reply(answer);
                });
            } catch (Exception e) {
                String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                main.post(() -> {
                    note("AI problem: " + reason);
                    reply(t("I could not get an answer. " + reason, "जवाब नहीं मिल पाया", "উত্তর পাইনি"));
                });
            }
        }).start();
    }

    private String t(String en, String hi, String bn) {
        return Info.pick(lang, en, hi, bn);
    }

    private String cancelled() {
        return t("Cancelled", "रद्द किया", "বাতিল করলাম");
    }

    private String city() {
        String city = getSharedPreferences("nova", MODE_PRIVATE).getString("city", "").trim();
        return city.isEmpty() ? "Kolkata" : city;
    }

    /** "रोहन" becomes "rohan", to match contacts saved in English. A call is always confirmed first. */
    @android.annotation.TargetApi(29)
    private static String latin(String name) {
        return android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(name)
                .replaceAll("(?<=[^aeiou ])a\\b", "");
    }

    /** Gets live information off the main thread, then speaks it. */
    private void fetch(java.util.concurrent.Callable<String> source) {
        stopListening();
        new Thread(() -> {
            try {
                String text = source.call();
                main.post(() -> reply(text));
            } catch (Exception e) {
                main.post(() -> {
                    note("Live information problem: " + e.getMessage());
                    reply(t("I could not get that right now", "अभी जानकारी नहीं मिल पाई", "এখন তথ্যটি পাইনি"));
                });
            }
        }).start();
    }

    private void openApp(String name) {
        PackageManager pm = getPackageManager();
        Intent launchers = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        String wanted = name.toLowerCase(Locale.ROOT).replaceAll("^(the|my) | (for me|please|now)$", "").replaceAll(" (app|application)$", "").replace(" ", "");
        String best = null;
        for (ResolveInfo app : pm.queryIntentActivities(launchers, 0)) {
            String label = app.loadLabel(pm).toString().toLowerCase(Locale.ROOT).replace(" ", "");
            if (label.equals(wanted)) { best = app.activityInfo.packageName; break; }
            if (best == null && wanted.length() > 2 && label.contains(wanted)) best = app.activityInfo.packageName;
        }
        if (wanted.equals("insta")) best = "com.instagram.android";
        if (best != null && pm.getLaunchIntentForPackage(best) == null) best = null;
        if (best == null) reply(t("I could not find the app " + name, name + " ऐप नहीं मिला", name + " অ্যাপ পাইনি"));
        else open(pm.getLaunchIntentForPackage(best), t("Opening " + name, name + " खोल रही हूँ", name + " খুলছি"));
    }

    /** Exact contact name only, so Nova never guesses who to call. */
    private String lookup(Uri uri, String nameColumn, String valueColumn, String name) {
        try (Cursor c = getContentResolver().query(uri, new String[] {valueColumn},
                nameColumn + " = ? COLLATE NOCASE", new String[] {name}, null)) {
            return c != null && c.moveToFirst() ? c.getString(0) : null;
        }
    }

    private String today() {
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        Uri.Builder uri = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri, day.getTimeInMillis());
        ContentUris.appendId(uri, day.getTimeInMillis() + 86_400_000L - 60_000L);
        StringBuilder events = new StringBuilder();
        try (Cursor c = getContentResolver().query(uri.build(), new String[] {CalendarContract.Instances.TITLE},
                null, null, CalendarContract.Instances.BEGIN)) {
            while (c != null && c.moveToNext()) events.append(c.getString(0)).append(". ");
        }
        return events.length() == 0 ? t("I found no events today.", "आज कोई कार्यक्रम नहीं है।", "আজ কোনো অনুষ্ঠান নেই।")
                : t("Today you have: ", "आज के कार्यक्रम: ", "আজকের অনুষ্ঠান: ") + events;
    }

    @Override
    public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        afterSpeech = null;
        stopListening();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
