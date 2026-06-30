package id.fadhel.safesight;

import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.android.material.button.MaterialButton;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.Locale;
import java.util.concurrent.ExecutionException;

public class OcrActivity extends AppCompatActivity {

    private PreviewView previewView;
    private TextRecognizer textRecognizer;
    private TextToSpeech tts;
    private ImageCapture imageCapture;
    private VoiceCommandManager voiceCommandManager;

    @OptIn(markerClass = ExperimentalGetImage.class)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ocr);

        previewView = findViewById(R.id.previewView);
        MaterialButton btnCapture = findViewById(R.id.btnCapture);

        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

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

        voiceCommandManager = new VoiceCommandManager(this, this::handleVoiceCommand);
        voiceCommandManager.start();

        startCamera();
        btnCapture.setOnClickListener(v -> captureAndRead());
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void handleVoiceCommand(String command) {
        if (command.contains("deteksi") || command.contains("objek")) {
            speak("Membuka deteksi objek");
            startActivity(new Intent(this, ObjectDetectionActivity.class));
            finish();
        } else if (command.contains("beranda") || command.contains("rumah") || command.contains("home")) {
            speak("Kembali ke beranda");
            startActivity(new Intent(this, MainActivity.class));
            finish();
        } else if (command.contains("pengaturan") || command.contains("setting")) {
            speak("Membuka pengaturan");
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (command.contains("baca") || command.contains("bacakan")) {
            captureAndRead();
        }
    }

    private void speak(String text) {
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "safesight_ocr");
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);

            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @androidx.camera.core.ExperimentalGetImage
    private void captureAndRead() {
        if (imageCapture == null) return;

        imageCapture.takePicture(ContextCompat.getMainExecutor(this), new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                if (image.getImage() != null) {
                    InputImage inputImage = InputImage.fromMediaImage(image.getImage(), image.getImageInfo().getRotationDegrees());
                    textRecognizer.process(inputImage)
                            .addOnSuccessListener(visionText -> {
                                String result = visionText.getText();
                                if (result.isEmpty()) {
                                    speak("Tidak ada teks terbaca");
                                } else {
                                    speak(result);
                                }
                            })
                            .addOnFailureListener(e -> speak("Gagal membaca teks"))
                            .addOnCompleteListener(task -> image.close());
                } else {
                    image.close();
                }
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                speak("Gagal mengambil gambar");
            }
        });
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