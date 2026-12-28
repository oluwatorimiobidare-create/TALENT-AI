package com.talent.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

/**
 * Talent's voice. Uses Android's built-in text-to-speech engine.
 * Your choices (voice, pitch, speed, on/off) are saved on the phone.
 */
public class Speaker implements TextToSpeech.OnInitListener {

    private static final float DEFAULT_PITCH = 0.88f; // below 1.0 = deeper
    private static final float DEFAULT_RATE = 0.95f;

    private final SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean ready = false;
    private boolean enabled;
    private float pitch;
    private float rate;

    public Speaker(Context c) {
        Context context = c.getApplicationContext();
        prefs = context.getSharedPreferences("talent", Context.MODE_PRIVATE);
        enabled = prefs.getBoolean("voice_on", true);
        pitch = prefs.getFloat("voice_pitch", DEFAULT_PITCH);
        rate = prefs.getFloat("voice_rate", DEFAULT_RATE);
        tts = new TextToSpeech(context, this);
    }

    /** Called by Android when the speech engine has started (or failed). */
    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) {
            ready = false;
            return;
        }
        // Talent's replies are in English, so use an English voice.
        tts.setLanguage(Locale.US);
        String saved = prefs.getString("voice_name", "");
        if (!saved.isEmpty()) {
            applyVoiceByName(saved);
        }
        tts.setPitch(pitch);
        tts.setSpeechRate(rate);
        ready = true;
    }

    private void applyVoiceByName(String name) {
        try {
            Set<Voice> all = tts.getVoices();
            if (all == null) {
                return;
            }
            for (Voice v : all) {
                if (v.getName().equals(name)) {
                    tts.setVoice(v);
                    return;
                }
            }
        } catch (Exception e) {
            // Keep the default voice.
        }
    }

    // ---------------------------------------------------------------
    // Speaking
    // ---------------------------------------------------------------
    public void speak(String text) {
        if (!enabled || !ready || text == null || text.isEmpty()) {
            return;
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "talent");
    }

    /** Speaks even when replies are turned off (used for voice previews). */
    private void preview(String text) {
        if (!ready) {
            return;
        }
        tts.setPitch(pitch);
        tts.setSpeechRate(rate);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview");
    }

    public void stop() {
        if (tts != null) {
            tts.stop();
        }
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        ready = false;
    }

    // ---------------------------------------------------------------
    // Voice commands. Returns a message, or null if not a voice command.
    // ---------------------------------------------------------------
    public String handleCommand(Activity activity, String lower) {
        String t = lower.replaceAll("[^a-z ]", "").replaceAll("\\s+", " ").trim();

        if (t.equals("change voice") || t.equals("choose voice")
                || t.equals("pick voice") || t.equals("voices")) {
            return showPicker(activity);
        }
        if (t.equals("deeper voice") || t.equals("deeper")
                || t.equals("make your voice deeper")) {
            return adjustPitch(-0.05f, "Deeper");
        }
        if (t.equals("higher voice") || t.equals("higher")
                || t.equals("make your voice higher")) {
            return adjustPitch(0.05f, "Higher");
        }
        if (t.equals("speak slower") || t.equals("slower")) {
            return adjustRate(-0.1f, "Slower");
        }
        if (t.equals("speak faster") || t.equals("faster")) {
            return adjustRate(0.1f, "Faster");
        }
        if (t.equals("reset voice")) {
            pitch = DEFAULT_PITCH;
            rate = DEFAULT_RATE;
            saveSettings();
            preview("My voice is back to normal.");
            return "Voice reset to the default pitch and speed.";
        }
        if (t.equals("stop talking") || t.equals("quiet") || t.equals("be quiet")) {
            stop();
            return "Okay, I'll be quiet.";
        }
        if (t.equals("voice off") || t.equals("mute") || t.equals("mute voice")) {
            enabled = false;
            stop();
            prefs.edit().putBoolean("voice_on", false).apply();
            return "Voice replies are off. Say \"voice on\" to turn them back on.";
        }
        if (t.equals("voice on") || t.equals("unmute") || t.equals("unmute voice")) {
            enabled = true;
            prefs.edit().putBoolean("voice_on", true).apply();
            preview("Voice replies are on.");
            return "Voice replies are on.";
        }
        return null;
    }

    private String adjustPitch(float delta, String word) {
        pitch = Math.max(0.5f, Math.min(1.3f, pitch + delta));
        saveSettings();
        preview("This is my voice now.");
        return word + " voice. Pitch is " + String.format(Locale.US, "%.2f", pitch)
                + " (1.00 is normal).";
    }

    private String adjustRate(float delta, String word) {
        rate = Math.max(0.6f, Math.min(1.5f, rate + delta));
        saveSettings();
        preview("This is my speed now.");
        return word + " speech. Speed is " + String.format(Locale.US, "%.2f", rate)
                + " (1.00 is normal).";
    }

    private void saveSettings() {
        prefs.edit().putFloat("voice_pitch", pitch).putFloat("voice_rate", rate).apply();
        if (ready) {
            tts.setPitch(pitch);
            tts.setSpeechRate(rate);
        }
    }

    // ---------------------------------------------------------------
    // Voice picker: tap a voice to hear it
    // ---------------------------------------------------------------
    private ArrayList<Voice> englishVoices() {
        ArrayList<Voice> list = new ArrayList<Voice>();
        try {
            Set<Voice> all = tts.getVoices();
            if (all != null) {
                for (Voice v : all) {
                    Set<String> features = v.getFeatures();
                    boolean notInstalled = features != null && features.contains(
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
                    if (v.getLocale().getLanguage().equals("en") && !notInstalled) {
                        list.add(v);
                    }
                }
            }
        } catch (Exception e) {
            // Return whatever we found.
        }
        Collections.sort(list, new Comparator<Voice>() {
            @Override
            public int compare(Voice a, Voice b) {
                return a.getName().compareTo(b.getName());
            }
        });
        return list;
    }

    private String showPicker(Activity activity) {
        if (!ready) {
            return "The voice engine isn't ready. Check that a text-to-speech engine "
                    + "is installed (search \"Text-to-speech\" in your phone's Settings).";
        }
        final ArrayList<Voice> voices = englishVoices();
        if (voices.isEmpty()) {
            return "I couldn't find any English voices. Install voice data in your "
                    + "phone's text-to-speech settings.";
        }

        String current = "";
        if (tts.getVoice() != null) {
            current = tts.getVoice().getName();
        }
        String[] labels = new String[voices.size()];
        int checked = -1;
        for (int i = 0; i < voices.size(); i++) {
            Voice v = voices.get(i);
            labels[i] = (i + 1) + ".  " + v.getName()
                    + (v.isNetworkConnectionRequired() ? "  (online)" : "");
            if (v.getName().equals(current)) {
                checked = i;
            }
        }

        new AlertDialog.Builder(activity)
                .setTitle("Pick a voice (tap to hear it)")
                .setSingleChoiceItems(labels, checked,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                Voice v = voices.get(which);
                                tts.setVoice(v);
                                prefs.edit().putString("voice_name", v.getName()).apply();
                                preview("Hello, I am Talent. How can I help?");
                            }
                        })
                .setPositiveButton("Done", null)
                .show();
        return "Tap a voice to hear it. Android doesn't say which are male, so try a few.";
    }
}
