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
        TextView title = new TextView(this);
        title.setText("NOVA\n\nStart once, then just say \"Nova\".\n");
        title.setTextSize(22);
        page.addView(title);
        language = new Spinner(this);
        language.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, NAMES));
        page.addView(language);
        button(page, "Start Nova", this::start);
        button(page, "Stop Nova", () -> stopService(new Intent(this, NovaService.class)));
        button(page, "Allow opening apps (needed once)", () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        button(page, "Allow screen control (optional)", () ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        setContentView(page);
        requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR, "android.permission.POST_NOTIFICATIONS"}, 1);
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
        startForegroundService(new Intent(this, NovaService.class)
                .putExtra("lang", TAGS[language.getSelectedItemPosition()]));
    }
}
