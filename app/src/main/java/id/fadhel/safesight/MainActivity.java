package id.fadhel.safesight;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;

public class MainActivity extends AppCompatActivity implements VoiceCommandManager.CommandCallback {

    private VoiceCommandManager voiceCommandManager;
    private TextToSpeech tts;
    private static final int REQ_PERMISSIONS = 200;

    // Tambahkan variabel statis untuk melacak status welcome message
    private static boolean isWelcomeSpoken = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initTts();
        checkPermissions();

        findViewById(R.id.cardObjectDetection).setOnClickListener(v ->
                startActivity(new Intent(this, ObjectDetectionActivity.class)));

        findViewById(R.id.cardOcr).setOnClickListener(v ->
                startActivity(new Intent(this, OcrActivity.class)));

        MaterialButton btnVoice = findViewById(R.id.btnVoiceCommand);
        btnVoice.setOnClickListener(v -> {
            if (voiceCommandManager != null) voiceCommandManager.resume();
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_detect) {
                startActivity(new Intent(this, ObjectDetectionActivity.class));
            } else if (id == R.id.nav_ocr) {
                startActivity(new Intent(this, OcrActivity.class));
            } else if (id == R.id.nav_settings) {
                startActivity(new Intent(this, SettingsActivity.class));
            }
            return true;
        });
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("id", "ID"));
                tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) {
                        if (voiceCommandManager != null) voiceCommandManager.pauseForTts();
                    }
                    @Override public void onDone(String utteranceId) {
                        if (voiceCommandManager != null) voiceCommandManager.resumeAfterTts();
                    }
                    @Override public void onError(String utteranceId) {
                        if (voiceCommandManager != null) voiceCommandManager.resumeAfterTts();
                    }
                });

                speakWelcomeGuide();
            }
        });
    }

    private void speakWelcomeGuide() {
        // Cek apakah pesan sudah pernah diucapkan di sesi ini
        if (!isWelcomeSpoken) {
            String narasi = "Anda berada di beranda SafeSight. "
                    + "Katakan deteksi objek untuk mengenali rintangan di sekitar Anda. "
                    + "Katakan baca teks untuk membacakan tulisan di depan kamera. "
                    + "Katakan pengaturan untuk membuka menu pengaturan. "
                    + "Dan katakan beranda kapan saja untuk kembali ke menu ini.";
            speak(narasi);

            // Ubah status menjadi true agar tidak diulang lagi
            isWelcomeSpoken = true;
        }
    }

    private void speak(String text) {
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "safesight_main");
    }

    private void checkPermissions() {
        String[] perms = {Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO};
        boolean needRequest = false;
        for (String p : perms) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                needRequest = true;
            }
        }
        if (needRequest) {
            ActivityCompat.requestPermissions(this, perms, REQ_PERMISSIONS);
        } else {
            voiceCommandManager = new VoiceCommandManager(this, this);
            voiceCommandManager.start();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            boolean allGranted = true;
            for (int result : grantResults) if (result != PackageManager.PERMISSION_GRANTED) allGranted = false;
            if (allGranted) {
                voiceCommandManager = new VoiceCommandManager(this, this);
                voiceCommandManager.start();
            }
        }
    }

    @Override
    public void onCommand(String command) {
        if (command.contains("deteksi") || command.contains("objek")) {
            speak("Membuka deteksi objek");
            startActivity(new Intent(this, ObjectDetectionActivity.class));
        } else if (command.contains("baca") || command.contains("teks") || command.contains("ocr")) {
            speak("Membuka pembaca teks");
            startActivity(new Intent(this, OcrActivity.class));
        } else if (command.contains("pengaturan") || command.contains("setting")) {
            speak("Membuka pengaturan");
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (command.contains("beranda") || command.contains("rumah") || command.contains("home")) {
            speak("Anda sudah di beranda");
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (voiceCommandManager != null) voiceCommandManager.pause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (voiceCommandManager != null) voiceCommandManager.resume();
    }

    @Override
    protected void onDestroy() {
        if (voiceCommandManager != null) voiceCommandManager.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}