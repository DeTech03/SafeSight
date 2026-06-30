package id.fadhel.safesight;

import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.objects.DetectedObject;
import com.google.mlkit.vision.objects.ObjectDetection;
import com.google.mlkit.vision.objects.ObjectDetector;
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions;

import android.content.Intent;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ObjectDetectionActivity extends AppCompatActivity {

    private PreviewView previewView;
    private TextView tvDetectedObject;
    private ObjectDetector objectDetector;
    private TextToSpeech tts;
    private Vibrator vibrator;
    private ExecutorService cameraExecutor;
    private VoiceCommandManager voiceCommandManager;
    private long lastSpokenTime = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_object_detection);

        previewView = findViewById(R.id.previewView);
        tvDetectedObject = findViewById(R.id.tvDetectedObject);
        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        cameraExecutor = Executors.newSingleThreadExecutor();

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
            }
        });

        ObjectDetectorOptions options = new ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableClassification()
                .build();
        objectDetector = ObjectDetection.getClient(options);

        voiceCommandManager = new VoiceCommandManager(this, this::handleVoiceCommand);
        voiceCommandManager.start();

        startCamera();
    }

    private void handleVoiceCommand(String command) {
        if (command.contains("baca") || command.contains("teks") || command.contains("ocr")) {
            speak("Membuka pembaca teks");
            startActivity(new Intent(this, OcrActivity.class));
            finish();
        } else if (command.contains("beranda") || command.contains("rumah") || command.contains("home")) {
            speak("Kembali ke beranda");
            startActivity(new Intent(this, MainActivity.class));
            finish();
        } else if (command.contains("pengaturan") || command.contains("setting")) {
            speak("Membuka pengaturan");
            startActivity(new Intent(this, SettingsActivity.class));
        }
    }

    private void speak(String text) {
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "safesight_detect");
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                imageAnalysis.setAnalyzer(cameraExecutor, this::analyzeImage);

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);

            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @androidx.camera.core.ExperimentalGetImage
    private void analyzeImage(@NonNull ImageProxy imageProxy) {
        if (imageProxy.getImage() != null) {
            InputImage image = InputImage.fromMediaImage(imageProxy.getImage(), imageProxy.getImageInfo().getRotationDegrees());

            objectDetector.process(image)
                    .addOnSuccessListener(detectedObjects -> handleResults(detectedObjects, imageProxy))
                    .addOnFailureListener(e -> imageProxy.close())
                    .addOnCompleteListener(task -> imageProxy.close());
        } else {
            imageProxy.close();
        }
    }

    private void handleResults(List<DetectedObject> objects, ImageProxy imageProxy) {
        if (objects.isEmpty()) {
            runOnUiThread(() -> tvDetectedObject.setText("Tidak ada objek terdeteksi"));
            return;
        }

        DetectedObject nearest = objects.get(0);
        android.graphics.Rect box = nearest.getBoundingBox();

        int frameArea = imageProxy.getWidth() * imageProxy.getHeight();
        int boxArea = box.width() * box.height();
        float proximityRatio = (float) boxArea / frameArea;

        String label = "Objek";
        if (!nearest.getLabels().isEmpty()) {
            label = nearest.getLabels().get(0).getText();
        }

        String finalLabel = label;
        runOnUiThread(() -> tvDetectedObject.setText("Terdeteksi: " + finalLabel));

        triggerHaptic(proximityRatio);
        speakIfNeeded(finalLabel, proximityRatio);
    }

    private void triggerHaptic(float proximityRatio) {
        if (vibrator == null || !vibrator.hasVibrator()) return;

        long duration;
        if (proximityRatio > 0.5f) duration = 400;
        else if (proximityRatio > 0.25f) duration = 200;
        else duration = 80;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }

    private void speakIfNeeded(String label, float proximityRatio) {
        long now = System.currentTimeMillis();
        if (now - lastSpokenTime < 2000) return;
        lastSpokenTime = now;

        String message = proximityRatio > 0.5f
                ? "Awas, " + label + " sangat dekat"
                : label + " di depan Anda";

        speak(message);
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
        cameraExecutor.shutdown();
        super.onDestroy();
    }
}