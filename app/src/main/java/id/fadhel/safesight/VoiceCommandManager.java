package id.fadhel.safesight;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Locale;

public class VoiceCommandManager {

    public interface CommandCallback {
        void onCommand(String command);
    }

    private final Context context;
    private final CommandCallback callback;
    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean ttsSpeaking = false;
    private boolean listeningEnabled = true;

    private static final String LOCALE_TAG = "id-ID";
    private static final long RESTART_DELAY = 600;

    public VoiceCommandManager(Context context, CommandCallback callback) {
        this.context = context;
        this.callback = callback;
    }

    public void start() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return;

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context);

        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, LOCALE_TAG);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LOCALE_TAG);
        recognizerIntent.putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", new String[]{LOCALE_TAG});
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);

        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}

            @Override
            public void onError(int error) {
                restart();
            }

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    callback.onCommand(matches.get(0).toLowerCase(Locale.ROOT));
                }
                restart();
            }

            @Override public void onPartialResults(Bundle partialResults) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        restart();
    }

    private void restart() {
        if (speechRecognizer == null || ttsSpeaking || !listeningEnabled) return;
        handler.postDelayed(() -> {
            if (speechRecognizer != null && !ttsSpeaking && listeningEnabled) {
                try {
                    speechRecognizer.startListening(recognizerIntent);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }, RESTART_DELAY);
    }

    public void pauseForTts() {
        ttsSpeaking = true;
        stopListening();
    }

    public void resumeAfterTts() {
        ttsSpeaking = false;
        restart();
    }

    public void stopListening() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void pause() {
        listeningEnabled = false;
        stopListening();
    }

    public void resume() {
        listeningEnabled = true;
        restart();
    }

    public void destroy() {
        listeningEnabled = false;
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
            speechRecognizer = null;
        }
    }
}