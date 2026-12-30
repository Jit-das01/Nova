package app.nova;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String[] NAMES = {"English", "हिन्दी", "বাংলা"};
    private static final String[] TAGS = {"en-IN", "hi-IN", "bn-IN"};
    private Spinner language;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(48, 160, 48, 48);
        page.setBackgroundColor(0xFF07060A);
        android.widget.ImageView logo = new android.widget.ImageView(this);
        logo.setImageResource(R.drawable.ic_nova);
        page.addView(logo, LinearLayout.LayoutParams.MATCH_PARENT, 320);
        TextView title = new TextView(this);
        title.setText("N O V A\n\nJust say \"Hello Nova\".\n");
        title.setGravity(android.view.Gravity.CENTER);
        title.setTextColor(0xFFFFB347);
        title.setTextSize(22);
        page.addView(title);
        language = new Spinner(this);
        language.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, NAMES));
        language.setSelection(getPreferences(MODE_PRIVATE).getInt("language", 0));
        page.addView(language);
        android.content.SharedPreferences settings = getSharedPreferences("nova", MODE_PRIVATE);
        android.widget.EditText name = field(page, "Your name", settings.getString("name", ""), android.text.InputType.TYPE_CLASS_TEXT);
        android.widget.EditText key = field(page, "Gemini API key (stays on this phone)", settings.getString("key", ""),
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        button(page, "Save settings", () -> {
            settings.edit().putString("name", name.getText().toString().trim()).putString("key", key.getText().toString().trim()).apply();
            start();
        });
        button(page, "Stop Nova", () -> stopService(new Intent(this, NovaService.class)));
        button(page, "Allow opening apps (needed once)", () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        button(page, "Teach Nova my voice", () -> startForegroundService(new Intent(this, NovaService.class)
                .putExtra("lang", TAGS[language.getSelectedItemPosition()]).putExtra("enroll", true)));
        button(page, "Turn off voice match", () -> {
            getSharedPreferences("voice", MODE_PRIVATE).edit().clear().apply();
            stopService(new Intent(this, NovaService.class));
            start();
        });
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setBackgroundColor(0xFF07060A);
        scroll.addView(page);
        setContentView(scroll);
        requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR, "android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Opening the app is enough: no Start button needed.
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) start();
    }

    private android.widget.EditText field(LinearLayout page, String hint, String value, int type) {
        android.widget.EditText box = new android.widget.EditText(this);
        box.setHint(hint);
        box.setText(value);
        box.setInputType(type);
        page.addView(box);
        return box;
    }

    private void button(LinearLayout page, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        page.addView(b);
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        getPreferences(MODE_PRIVATE).edit().putInt("language", language.getSelectedItemPosition()).apply();
        startForegroundService(new Intent(this, NovaService.class)
                .putExtra("lang", TAGS[language.getSelectedItemPosition()]));
    }
}
