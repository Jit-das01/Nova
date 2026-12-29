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

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getStringExtra("lang") != null) lang = intent.getStringExtra("lang");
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
        if (model == null && !loading) {
            loading = true;
            StorageService.unpack(this, "model-en-us", "model",
                    loaded -> { model = loaded; waitForWakeWord(); },
                    error -> stopSelf());
        }
        return START_NOT_STICKY;
    }

    private void waitForWakeWord() {
        stopListening();
        try {
            wake = new Recognizer(model, 16000.0f, "[\"nova\", \"hey nova\", \"[unk]\"]");
            wakeService = new SpeechService(wake, 16000.0f);
            wakeService.startListening(new org.vosk.android.RecognitionListener() {
                private boolean woke;
                private void check(String json) {
                    if (woke || !json.contains("nova")) return;
                    woke = true;
                    main.post(() -> { stopListening(); say("Yes?", NovaService.this::listenForCommand); });
                }
                @Override public void onPartialResult(String json) { check(json); }
                @Override public void onResult(String json) { check(json); }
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
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle results) {
                ArrayList<String> words = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (words == null || words.isEmpty()) { pending = null; waitForWakeWord(); }
                else handle(words.get(0));
            }
            @Override public void onError(int code) { pending = null; waitForWakeWord(); }
            @Override public void onReadyForSpeech(Bundle b) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) { }
            @Override public void onEvent(int type, Bundle b) { }
        });
        recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang));
    }

    private void say(String text, Runnable then) {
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
        say(text, this::waitForWakeWord);
    }

    private void confirm(String question, Runnable action) {
        pending = action;
        say(question + " Say yes or no.", this::listenForCommand);
    }

    private void handle(String spoken) {
        if (pending != null) {
            Runnable action = pending;
            pending = null;
            if (spoken.toLowerCase(Locale.ROOT).matches("(yes.*|हाँ.*|हां.*|হ্যাঁ.*)")) action.run();
            else reply("Cancelled");
            return;
        }
        String[] c = Commands.parse(spoken);
        try {
            switch (c[0]) {
                case "time": reply(new SimpleDateFormat("h:mm a", Locale.forLanguageTag(lang)).format(new Date())); break;
                case "date": reply(new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.forLanguageTag(lang)).format(new Date())); break;
                case "call": {
                    String number = lookup(Phone.CONTENT_URI, Phone.DISPLAY_NAME, Phone.NUMBER, c[1]);
                    if (number == null) reply("I could not find " + c[1]);
                    else confirm("Call " + c[1] + "?", () -> {
                        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) { reply("Allow phone permission first"); return; }
                        getSystemService(android.telecom.TelecomManager.class).placeCall(Uri.fromParts("tel", number, null), new Bundle());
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
                case "alarm":
                    open(new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(c[1]))
                            .putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(c[2])).putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Setting your alarm");
                    break;
                case "timer":
                    open(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Integer.parseInt(c[1]))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Starting your timer");
                    break;
                case "calendar": reply(today()); break;
                case "open": openApp(c[1]); break;
                default: reply("I don't know that command yet");
            }
        } catch (Exception e) {
            reply("I could not do that. Please check my permissions.");
        }
    }

    private void open(Intent intent, String message) {
        if (!android.provider.Settings.canDrawOverlays(this)) { reply("Open Nova and allow opening apps first"); return; }
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        reply(message);
    }

    private void openApp(String name) {
        PackageManager pm = getPackageManager();
        Intent launchers = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : pm.queryIntentActivities(launchers, 0)) {
            if (app.loadLabel(pm).toString().equalsIgnoreCase(name)) {
                open(pm.getLaunchIntentForPackage(app.activityInfo.packageName), "Opening " + name);
                return;
            }
        }
        reply("I could not find the app " + name);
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
        return events.length() == 0 ? "I found no events today" : "Today you have: " + events;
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
