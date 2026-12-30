package app.nova;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String[] NAMES = {"English", "हिन्दी", "বাংলা"};
    private static final String[] TAGS = {"en-IN", "hi-IN", "bn-IN"};
    private final Handler main = new Handler(Looper.getMainLooper());
    private Spinner language;
    private TextView status, log;

    private Button allow;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            boolean mic = granted(Manifest.permission.RECORD_AUDIO), over = Settings.canDrawOverlays(MainActivity.this);
            status.setText(!mic ? "Allow the microphone to begin" : over ? "● Ready, hands free" : "● Ready. One tap needed to open apps");
            allow.setVisibility(over ? android.view.View.GONE : android.view.View.VISIBLE);
            log.setText(getSharedPreferences("log", MODE_PRIVATE).getString("lines", "Try: \"Hello Nova\", then \"What can you do?\""));
            main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), 0, dp(20), dp(32));

        TextView title = text(page, "N O V A", 34, 0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        status = text(page, "", 14, 0xFF9BE8FF);
        status.setGravity(Gravity.CENTER);

        button(page, "🎙  Tap to talk, or say \"Hello Nova\"", () -> {
            if (granted(Manifest.permission.RECORD_AUDIO)) startForegroundService(service().putExtra("talk", true));
            else start();
        });
        LinearLayout info = card(page);
        log = text(info, "", 15, 0xFFE4DFFF);

        allow = button(page, "Allow opening apps", () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(android.view.View.GONE);
        button(page, "⚙  Settings", () -> panel.setVisibility(
                panel.getVisibility() == android.view.View.GONE ? android.view.View.VISIBLE : android.view.View.GONE));
        page.addView(panel);

        LinearLayout settingsCard = card(panel);
        SharedPreferences settings = getSharedPreferences("nova", MODE_PRIVATE);
        settings.edit().remove("key").apply(); // the key now lives on the server
        language = new Spinner(this);
        language.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, NAMES));
        selectLanguage();
        settingsCard.addView(language);
        EditText name = field(settingsCard, "Your name", settings.getString("name", ""), InputType.TYPE_CLASS_TEXT);
        EditText city = field(settingsCard, "City for weather (Kolkata)", settings.getString("city", ""), InputType.TYPE_CLASS_TEXT);
        button(settingsCard, "Save", () -> {
            settings.edit().putString("name", name.getText().toString().trim())
                    .putString("city", city.getText().toString().trim())
                    .putString("lang", TAGS[language.getSelectedItemPosition()]).apply();
            start();
        });
        button(panel, "Teach Nova my voice", () -> startForegroundService(service().putExtra("enroll", true)));
        button(panel, "Turn off voice match", () -> {
            getSharedPreferences("voice", MODE_PRIVATE).edit().clear().apply();
            stopService(new Intent(this, NovaService.class));
            start();
        });
        button(panel, "Stop Nova", () -> stopService(new Intent(this, NovaService.class)));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        FrameLayout root = new FrameLayout(this);
        root.addView(new GalaxyView(this));
        FrameLayout.LayoutParams below = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        below.topMargin = dp(245); // keeps content clear of the star
        root.addView(scroll, below);
        setContentView(root);
        requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR, "android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        selectLanguage(); // it may have been changed by voice
        if (granted(Manifest.permission.RECORD_AUDIO)) start();
        main.post(refresh);
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(refresh);
        super.onPause();
    }

    private void selectLanguage() {
        String saved = getSharedPreferences("nova", MODE_PRIVATE).getString("lang", "en-IN");
        language.setSelection(Math.max(0, java.util.Arrays.asList(TAGS).indexOf(saved)));
    }

    private boolean granted(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private Intent service() {
        return new Intent(this, NovaService.class);
    }

    private void start() {
        if (!granted(Manifest.permission.RECORD_AUDIO)) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        startForegroundService(service());
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable shape(int... colors) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), 0x6622E4FF);
        return d;
    }

    private LinearLayout card(LinearLayout page) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(shape(0x99160F3A, 0x990B0822));
        add(page, card);
        return card;
    }

    private void add(LinearLayout parent, android.view.View child) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(12);
        parent.addView(child, p);
    }

    private TextView text(LinearLayout parent, String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        parent.addView(t);
        return t;
    }

    private EditText field(LinearLayout parent, String hint, String value, int type) {
        EditText box = new EditText(this);
        box.setHint(hint);
        box.setHintTextColor(0xFF8A83B5);
        box.setTextColor(0xFFFFFFFF);
        box.setText(value);
        box.setInputType(type);
        parent.addView(box);
        return box;
    }

    private Button button(LinearLayout parent, String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(shape(0xFF1B6C9E, 0xFF5B2DB5));
        b.setOnClickListener(v -> action.run());
        add(parent, b);
        return b;
    }
}
