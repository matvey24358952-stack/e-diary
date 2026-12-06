package com.diary.app;

import android.Manifest;
import android.os.Handler;
import android.os.Looper;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

/**
 * Offline speech recognition backed by Vosk. Used when the device has no Google
 * speech service (the plugin is shipped with the small Russian model in assets).
 */
@CapacitorPlugin(name = "VoskSpeech", permissions = {
        @Permission(alias = "speech", strings = { Manifest.permission.RECORD_AUDIO })
})
public class VoskSpeechPlugin extends Plugin implements RecognitionListener {

    private Model model;
    private Recognizer recognizer;
    private SpeechService speechService;
    private boolean listening = false;

    @PluginMethod
    public void available(PluginCall call) {
        JSObject result = new JSObject();
        result.put("available", true);
        call.resolve(result);
    }

    @PluginMethod
    public void start(PluginCall call) {
        if (getPermissionState("speech") != PermissionState.GRANTED) {
            requestPermissionForAlias("speech", call, "permissionCallback");
            return;
        }
        startRecognition(call);
    }

    @PermissionCallback
    private void permissionCallback(PluginCall call) {
        if (getPermissionState("speech") == PermissionState.GRANTED) {
            startRecognition(call);
        } else {
            call.reject("denied");
        }
    }

    private void startRecognition(PluginCall call) {
        if (listening) {
            call.resolve();
            return;
        }
        if (model != null) {
            launch(call);
            return;
        }
        StorageService.unpack(
                getContext(),
                "vosk-model-ru",
                "vosk-model-ru",
                loaded -> {
                    model = loaded;
                    launch(call);
                },
                error -> call.reject("model: " + (error == null ? "unknown" : error.getMessage()))
        );
    }

    private void launch(PluginCall call) {
        try {
            recognizer = new Recognizer(model, 16000.0f);
            speechService = new SpeechService(recognizer, 16000.0f);
            speechService.startListening(this);
            listening = true;
            call.resolve();
        } catch (Exception e) {
            call.reject("start: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        stopInternal();
        call.resolve();
    }

    private void stopInternal() {
        listening = false;
        if (speechService != null) {
            try {
                speechService.stop();
            } catch (Exception ignored) {
            }
            try {
                speechService.shutdown();
            } catch (Exception ignored) {
            }
            speechService = null;
        }
        if (recognizer != null) {
            try {
                recognizer.close();
            } catch (Exception ignored) {
            }
            recognizer = null;
        }
    }

    @Override
    public void onPartialResult(String hypothesis) {
        String text = readField(hypothesis, "partial");
        if (!text.isEmpty()) {
            JSObject result = new JSObject();
            result.put("text", text);
            notifyListeners("partial", result);
        }
    }

    @Override
    public void onResult(String hypothesis) {
        finishWith(readField(hypothesis, "text"));
    }

    @Override
    public void onFinalResult(String hypothesis) {
        finishWith(readField(hypothesis, "text"));
    }

    private void finishWith(String text) {
        if (!text.isEmpty()) {
            JSObject result = new JSObject();
            result.put("text", text);
            notifyListeners("result", result);
        }
        listening = false;
        notifyListeners("end", new JSObject());
        // Give the JS side a moment to consume the result, then release the microphone.
        new Handler(Looper.getMainLooper()).postDelayed(this::stopInternal, 400);
    }

    @Override
    public void onError(Exception exception) {
        listening = false;
        JSObject result = new JSObject();
        result.put("message", exception == null ? "error" : String.valueOf(exception.getMessage()));
        notifyListeners("error", result);
        notifyListeners("end", new JSObject());
    }

    @Override
    public void onTimeout() {
        listening = false;
        notifyListeners("end", new JSObject());
    }

    @Override
    protected void handleOnDestroy() {
        stopInternal();
        super.handleOnDestroy();
    }

    private static String readField(String json, String field) {
        if (json == null) {
            return "";
        }
        try {
            return new JSONObject(json).optString(field, "").trim();
        } catch (Exception e) {
            return "";
        }
    }
}
