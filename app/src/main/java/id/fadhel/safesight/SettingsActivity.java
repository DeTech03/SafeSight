package id.fadhel.safesight;

import android.content.SharedPreferences;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.materialswitch.MaterialSwitch;

public class SettingsActivity extends AppCompatActivity {

    public static final String PREFS = "safesight_prefs";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        MaterialSwitch switchHaptic = findViewById(R.id.switchHaptic);
        MaterialSwitch switchTts = findViewById(R.id.switchTts);

        switchHaptic.setChecked(prefs.getBoolean("haptic_enabled", true));
        switchTts.setChecked(prefs.getBoolean("tts_enabled", true));

        switchHaptic.setOnCheckedChangeListener((btn, isChecked) ->
                prefs.edit().putBoolean("haptic_enabled", isChecked).apply());

        switchTts.setOnCheckedChangeListener((btn, isChecked) ->
                prefs.edit().putBoolean("tts_enabled", isChecked).apply());
    }
}