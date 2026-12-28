package com.talent.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * Talent - Stage 4: HUD dashboard.
 * Orb = microphone button. Below it: clock, battery, storage, memory, CPU,
 * weather, network and device panels. Commands go through AppLauncher.
 */
public class MainActivity extends Activity {

    private static final int REQUEST_RECORD_AUDIO = 1;
    private static final int CYAN = Color.rgb(127, 246, 255);
    private static final int DIM = Color.rgb(120, 160, 170);
    private static final int ACCENT = Color.rgb(0, 229, 255);
    private static final int AMBER = Color.rgb(255, 193, 7);
    private static final int RED = Color.rgb(255, 82, 82);
    private static final long WEATHER_REFRESH_MS = 15 * 60 * 1000L;

    // Voice and typing
    private TextView orbHint;
    private TextView statusText;
    private TextView heardText;
    private EditText typedInput;
    private OrbView orb;
    private SpeechRecognizer recognizer;
    private boolean isListening = false;

    // Dashboard
    private SystemStats stats;
    private GaugeView batteryGauge;
    private GaugeView storageGauge;
    private GaugeView ramGauge;
    private GaugeView cpuGauge;
    private GaugeView weatherGauge;
    private TextView weatherInfo;
    private TextView networkInfo;
    private TextView deviceInfo;
    private SparkView spark;
    private ThemeManager themeManager;
    private SchoolMap schoolMap;
    private Speaker speaker;
    private AIEngine aiEngine;

    // Weather
    private String city = "";
    private long lastWeatherTime = -1;
    private boolean weatherLoading = false;
    private WeatherService.Result lastWeather = null;
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm", Locale.getDefault());

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable typingTask;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        stats = new SystemStats(this);
        themeManager = new ThemeManager(this);
        schoolMap = new SchoolMap(this, new SchoolMap.Output() {
            @Override
            public void onStatus(String message) {
                say(message);
            }
        });
        speaker = new Speaker(this);
        aiEngine = new AIEngine(handler);
        city = getSharedPreferences("talent", MODE_PRIVATE).getString("city", "");
        buildScreen();
        updateWeatherPanel();
    }

    // ---------------------------------------------------------------
    // Screen (built in code, so we need no layout files)
    // ---------------------------------------------------------------
    private void buildScreen() {
        FrameLayout frame = new FrameLayout(this);
        frame.addView(new HudBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(40), dp(20), dp(32));

        TextView online = mono("SYSTEM ONLINE", 12, Color.argb(190, 127, 246, 255));
        online.setLetterSpacing(0.15f);
        online.setGravity(Gravity.CENTER);
        root.addView(online, params(0));

        TextView title = new TextView(this);
        title.setText("TALENT");
        title.setTextSize(36);
        title.setTextColor(CYAN);
        title.setLetterSpacing(0.35f);
        title.setShadowLayer(dp(10), 0, 0, ACCENT);
        title.setGravity(Gravity.CENTER);
        root.addView(title, params(16));

        TextView subtitle = mono("YOUR PERSONAL ASSISTANT", 12, DIM);
        subtitle.setLetterSpacing(0.2f);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, params(4));

        // The orb is the microphone button.
        orb = new OrbView(this);
        orb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                onMicTapped();
            }
        });
        LinearLayout.LayoutParams orbParams =
                new LinearLayout.LayoutParams(dp(260), dp(260));
        orbParams.topMargin = dp(12);
        orbParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(orb, orbParams);

        orbHint = mono("TAP THE ORB TO SPEAK", 12, DIM);
        orbHint.setLetterSpacing(0.2f);
        orbHint.setGravity(Gravity.CENTER);
        root.addView(orbHint, params(2));

        heardText = mono("> heard: (nothing yet)", 16, Color.WHITE);
        heardText.setGravity(Gravity.CENTER);
        root.addView(heardText, params(16));

        statusText = mono("", 14, CYAN);
        statusText.setGravity(Gravity.CENTER);
        root.addView(statusText, params(8));

        // ---- Dashboard ----
        root.addView(sectionLabel("// TIME"), params(28));
        ClockView clock = new ClockView(this);
        LinearLayout.LayoutParams clockParams =
                new LinearLayout.LayoutParams(dp(270), dp(270));
        clockParams.topMargin = dp(6);
        clockParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(clock, clockParams);

        root.addView(sectionLabel("// POWER AND STORAGE"), params(20));
        batteryGauge = newGauge();
        storageGauge = newGauge();
        root.addView(row(batteryGauge, storageGauge), params(8));

        root.addView(sectionLabel("// MEMORY AND PROCESSOR"), params(16));
        ramGauge = newGauge();
        cpuGauge = newGauge();
        root.addView(row(ramGauge, cpuGauge), params(8));

        root.addView(sectionLabel("// WEATHER"), params(16));
        root.addView(buildWeatherPanel(), params(8));

        root.addView(sectionLabel("// NETWORK"), params(16));
        root.addView(buildNetworkPanel(), params(8));

        root.addView(sectionLabel("// DEVICE"), params(16));
        deviceInfo = mono("", 13, Color.WHITE);
        deviceInfo.setBackground(hudBox());
        deviceInfo.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(deviceInfo, params(8));

        // ---- Typed commands ----
        typedInput = new EditText(this);
        typedInput.setHint("or type: open Bluetooth settings");
        typedInput.setHintTextColor(Color.GRAY);
        typedInput.setTextColor(Color.WHITE);
        typedInput.setTypeface(Typeface.MONOSPACE);
        typedInput.setSingleLine(true);
        typedInput.setBackground(hudBox());
        typedInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(typedInput, params(28));

        Button runButton = new Button(this);
        runButton.setText("RUN TYPED COMMAND");
        runButton.setTextColor(CYAN);
        runButton.setTypeface(Typeface.MONOSPACE);
        runButton.setBackground(hudBox());
        runButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                String typed = typedInput.getText().toString();
                heardText.setText("> heard: " + typed);
                handleCommand(typed);
            }
        });
        root.addView(runButton, params(10));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(themeManager.wrap(frame));

        setStatus("Try: open Chrome, weather in London, or say help.");
    }

    private View buildWeatherPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setBackground(hudBox());
        panel.setPadding(dp(8), dp(8), dp(14), dp(8));

        weatherGauge = new GaugeView(this);
        panel.addView(weatherGauge, new LinearLayout.LayoutParams(dp(150), dp(150)));

        weatherInfo = mono("", 14, Color.WHITE);
        panel.addView(weatherInfo, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        panel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCityDialog();
            }
        });
        return panel;
    }

    private View buildNetworkPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(hudBox());
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));

        networkInfo = mono("", 13, Color.WHITE);
        panel.addView(networkInfo, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        spark = new SparkView(this);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64));
        sp.topMargin = dp(10);
        panel.addView(spark, sp);
        return panel;
    }

    private GaugeView newGauge() {
        GaugeView g = new GaugeView(this);
        g.setBackground(hudBox());
        return g;
    }

    private LinearLayout row(View left, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, dp(165), 1f);
        a.setMargins(0, 0, dp(5), 0);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, dp(165), 1f);
        b.setMargins(dp(5), 0, 0, 0);
        row.addView(left, a);
        row.addView(right, b);
        return row;
    }

    private TextView sectionLabel(String text) {
        TextView t = mono(text, 12, DIM);
        t.setLetterSpacing(0.2f);
        return t;
    }

    private TextView mono(String text, int sizeSp, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sizeSp);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextColor(color);
        return t;
    }

    /** A box with a thin glowing-cyan outline. */
    private GradientDrawable hudBox() {
        GradientDrawable box = new GradientDrawable();
        box.setColor(Color.argb(40, 0, 229, 255));
        box.setStroke(dp(1), Color.argb(170, 127, 246, 255));
        box.setCornerRadius(dp(6));
        return box;
    }

    private LinearLayout.LayoutParams params(int topMarginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topMarginDp);
        return p;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Shows a message and also speaks it aloud. */
    private void say(String message) {
        setStatus(message);
        if (speaker != null) {
            speaker.speak(message);
        }
    }
    /** Shows a message with a typing effect. */
    private void setStatus(final String message) {
        if (typingTask != null) {
            handler.removeCallbacks(typingTask);
        }
        statusText.setText("");
        final int[] shown = {0};
        typingTask = new Runnable() {
            @Override
            public void run() {
                shown[0] = Math.min(message.length(), shown[0] + 2);
                statusText.setText(message.substring(0, shown[0]));
                if (shown[0] < message.length()) {
                    handler.postDelayed(this, 16);
                }
            }
        };
        handler.post(typingTask);
    }

    /** Displays real incoming AI text without waiting for the full answer. */
    private void setStreamingStatus(final String message) {
        if (typingTask != null) {
            handler.removeCallbacks(typingTask);
            typingTask = null;
        }
        statusText.setText(message);
    }


    // ---------------------------------------------------------------
    // Dashboard refresh: once a second, only while the app is on screen
    // ---------------------------------------------------------------
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            stats.refresh();
            updatePanels();
            if (!city.isEmpty() && !weatherLoading
                    && (lastWeatherTime < 0 || SystemClock.elapsedRealtime()
                    - lastWeatherTime > WEATHER_REFRESH_MS)) {
                fetchWeather();
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
        themeManager.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        themeManager.pause();
        if (speaker != null) {
            speaker.stop();
        }
        // Privacy: never keep the microphone open once you leave the app.
        if (isListening) {
            stopListening();
            setStatus("Stopped listening because you left the app.");
        }
    }

    private void updatePanels() {
        SystemStats s = stats;

        // Battery
        int b = s.batteryPercent;
        if (b >= 0 && b <= 15 && !s.charging) {
            batteryGauge.setAccent(RED);
        } else if (b >= 0 && b <= 30 && !s.charging) {
            batteryGauge.setAccent(AMBER);
        } else {
            batteryGauge.setAccent(ACCENT);
        }
        batteryGauge.set(s.charging ? "CHARGING" : "BATTERY",
                b >= 0 ? b + "%" : "N/A",
                s.batteryTempC > 0
                        ? String.format(Locale.US, "%.0f\u00B0C", s.batteryTempC) : "",
                b >= 0 ? b / 100f : -1f);

        // Storage (the phone's user-data partition)
        if (s.storageTotal > 0) {
            float used = (s.storageTotal - s.storageFree) / (float) s.storageTotal;
            storageGauge.setAccent(used > 0.9f ? RED : (used > 0.8f ? AMBER : ACCENT));
            storageGauge.set("STORAGE", Math.round(used * 100) + "%",
                    formatBytes(s.storageFree) + " free", used);
        } else {
            storageGauge.set("STORAGE", "N/A", "", -1f);
        }

        // Memory
        if (s.ramTotal > 0) {
            float used = (s.ramTotal - s.ramFree) / (float) s.ramTotal;
            ramGauge.setAccent(used > 0.9f ? RED : (used > 0.8f ? AMBER : ACCENT));
            ramGauge.set("MEMORY", Math.round(used * 100) + "%",
                    formatBytes(s.ramFree) + " free", used);
        } else {
            ramGauge.set("MEMORY", "N/A", "", -1f);
        }

        // CPU (what Android lets us see)
        if (s.cpuFraction >= 0) {
            cpuGauge.setAccent(s.cpuFraction > 0.9f ? RED
                    : (s.cpuFraction > 0.75f ? AMBER : ACCENT));
            cpuGauge.set("CPU (" + s.cpuSource + ")",
                    Math.round(s.cpuFraction * 100) + "%", s.cpuCores + " cores",
                    s.cpuFraction);
        } else {
            cpuGauge.set("CPU", "N/A", "blocked by Android", -1f);
        }

        // Network
        StringBuilder net = new StringBuilder();
        net.append("NETWORK  ").append(s.networkType).append("\n");
        if (s.networkType.equals("WI-FI")) {
            net.append("LINK SPEED  ")
                    .append(s.wifiLinkMbps > 0 ? s.wifiLinkMbps + " Mbps" : "--")
                    .append("\nSIGNAL      ")
                    .append(s.wifiSignalPercent >= 0 ? s.wifiSignalPercent + "%" : "--")
                    .append("\n");
        }
        net.append("DOWN  ").append(formatMbps(s.downMbps))
                .append("\nUP    ").append(formatMbps(s.upMbps));
        networkInfo.setText(net.toString());
        spark.add(s.downMbps);

        // Device
        deviceInfo.setText("MODEL    " + Build.MANUFACTURER + " " + Build.MODEL
                + "\nANDROID  " + Build.VERSION.RELEASE
                + "\nUPTIME   " + formatUptime(s.uptimeMs)
                + "\nCORES    " + s.cpuCores);
    }

    private String formatBytes(long bytes) {
        return String.format(Locale.US, "%.1f GB", bytes / 1073741824.0);
    }

    private String formatMbps(float v) {
        return String.format(Locale.US, "%.2f Mbps", v);
    }

    private String formatUptime(long ms) {
        long minutes = ms / 60000;
        long days = minutes / (60 * 24);
        long hours = (minutes / 60) % 24;
        long mins = minutes % 60;
        return days + "d " + hours + "h " + mins + "m";
    }

    // ---------------------------------------------------------------
    // Weather
    // ---------------------------------------------------------------
    private void fetchWeather() {
        if (city.isEmpty()) {
            updateWeatherPanel();
            return;
        }
        weatherLoading = true;
        lastWeatherTime = SystemClock.elapsedRealtime();
        updateWeatherPanel();
        WeatherService.fetch(city, handler, new WeatherService.Listener() {
            @Override
            public void onWeather(WeatherService.Result result) {
                weatherLoading = false;
                lastWeather = result;
                if (!result.ok) {
                    // Try again in about 3 minutes instead of 15.
                    lastWeatherTime = SystemClock.elapsedRealtime()
                            - WEATHER_REFRESH_MS + 3 * 60 * 1000L;
                }
                updateWeatherPanel();
            }
        });
    }

    private void updateWeatherPanel() {
        if (city.isEmpty()) {
            weatherGauge.set("WEATHER", "--", "", -1f);
            weatherInfo.setText("No city set.\nTap here, or say\n\"weather in London\".");
            return;
        }
        if (lastWeather == null) {
            weatherGauge.set(city.toUpperCase(Locale.ROOT), "...", "loading", -1f);
            weatherInfo.setText("Loading weather for " + city + "...");
            return;
        }
        if (!lastWeather.ok) {
            weatherGauge.set(city.toUpperCase(Locale.ROOT), "N/A", "", -1f);
            weatherInfo.setText(lastWeather.message + "\nTap here to change city.");
            return;
        }
        WeatherService.Result w = lastWeather;
        float frac = Math.max(0f, Math.min(1f, (w.tempC + 10f) / 50f));
        weatherGauge.set(w.city.toUpperCase(Locale.ROOT),
                Math.round(w.tempC) + "\u00B0", "", frac);
        weatherInfo.setText(w.description
                + "\nHUMIDITY " + (w.humidity >= 0 ? w.humidity + "%" : "--")
                + "\nWIND " + Math.round(w.windKmh) + " km/h"
                + "\nUPDATED " + timeFormat.format(new Date())
                + "\nTap to change city");
    }

    private void showCityDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("e.g. London");
        input.setText(city);
        new AlertDialog.Builder(this)
                .setTitle("Weather city")
                .setMessage("Talent sends only this city name to Open-Meteo, a free "
                        + "weather service, to look up the weather. No account, no key, "
                        + "and no location permission.")
                .setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        saveCity(input.getText().toString().trim());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveCity(String newCity) {
        city = newCity;
        getSharedPreferences("talent", MODE_PRIVATE).edit()
                .putString("city", city).apply();
        lastWeather = null;
        lastWeatherTime = -1;
        if (city.isEmpty()) {
            updateWeatherPanel();
        } else {
            fetchWeather();
        }
    }

    // ---------------------------------------------------------------
    // Orb tap + microphone permission
    // ---------------------------------------------------------------
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        String message = themeManager.onActivityResult(requestCode, resultCode, data);
        if (message != null) {
            setStatus(message);
        }
    }
    private void onMicTapped() {
        if (isListening) {
            stopListening();
            setStatus("Stopped listening.");
            return;
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startListening();
        } else {
            // Explain BEFORE asking.
            new AlertDialog.Builder(this)
                    .setTitle("Microphone permission")
                    .setMessage("Talent needs the microphone only when you tap the orb, "
                            + "to hear ONE voice command. It stops listening as soon as "
                            + "it has heard you, and never listens in the background."
                            + "\n\nYour phone's speech service (for example Google's) "
                            + "does the actual speech-to-text.")
                    .setPositiveButton("Continue", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            requestPermissions(
                                    new String[]{Manifest.permission.RECORD_AUDIO},
                                    REQUEST_RECORD_AUDIO);
                        }
                    })
                    .setNegativeButton("Not now", null)
                    .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening();
            } else {
                setStatus("Microphone permission was denied. You can still type "
                        + "commands, or allow it in Settings > Apps > Talent > Permissions.");
            }
        }
    }

    // ---------------------------------------------------------------
    // Listening for exactly one command
    // ---------------------------------------------------------------
    private void startListening() {
        speaker.stop();
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("No speech recognition service found on this phone. "
                    + "Install or enable the Google app, or type commands instead.");
            return;
        }

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(listener);

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

        isListening = true;
        orb.setListening(true);
        orbHint.setText("LISTENING...");
        setStatus("Starting the microphone...");
        recognizer.startListening(intent);
    }

    /** Stops the microphone and frees the speech service. */
    private void stopListening() {
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        isListening = false;
        orb.setListening(false);
        orbHint.setText("TAP THE ORB TO SPEAK");
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override
        public void onReadyForSpeech(Bundle params) {
            setStatus("Listening... say one command.");
        }

        /** Android tells us how loud you are: the orb's bars follow it. */
        @Override
        public void onRmsChanged(float rmsdB) {
            orb.setLevel((rmsdB + 2f) / 12f);
        }

        @Override
        public void onResults(Bundle results) {
            ArrayList<String> matches =
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            stopListening(); // one command only, then stop
            if (matches == null || matches.isEmpty()) {
                setStatus("I didn't catch that. Tap the orb and try again.");
                return;
            }
            String heard = matches.get(0);
            heardText.setText("> heard: " + heard);
            handleCommand(heard);
        }

        @Override
        public void onError(int error) {
            stopListening();
            setStatus(describeError(error));
        }

        @Override public void onBeginningOfSpeech() { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onPartialResults(Bundle partialResults) { }
        @Override public void onEvent(int eventType, Bundle params) { }
    };

    private String describeError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "I couldn't understand that. Tap the orb and try again.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "I didn't hear anything. Tap the orb and try again.";
            case SpeechRecognizer.ERROR_AUDIO:
                return "Microphone problem. Is another app using the microphone?";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Speech recognition needs an internet connection. Check your network.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Microphone permission is missing. Allow it in Settings > Apps > Talent.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "The speech service is busy. Wait a moment and try again.";
            case SpeechRecognizer.ERROR_SERVER:
                return "The speech service had a problem. Try again later.";
            default:
                return "Speech recognition failed (error code " + error + "). Try again.";
        }
    }

    // ---------------------------------------------------------------
    // Commands: weather first, then AppLauncher for everything else
    // ---------------------------------------------------------------
    private void handleCommand(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            say("Nothing to do yet. Say or type a command first.");
            return;
        }
        orb.flash(); // bright ring when a command runs

        String lower = rawText.toLowerCase(Locale.ROOT).trim();
        String mapReply = schoolMap.handleCommand(lower);
        if (mapReply != null) {
            say(mapReply);
            return;
        }
        String themeReply = themeManager.handleCommand(this, lower);
        if (themeReply != null) {
            setStatus(themeReply);
            return;
        }

        String[] cityStarts = {"weather in ", "set my city to ", "set city to ",
                "set city "};
        for (String start : cityStarts) {
            if (lower.startsWith(start)) {
                String newCity = lower.substring(start.length()).trim();
                if (!newCity.isEmpty()) {
                    saveCity(newCity);
                    say("Getting the weather for " + newCity + "...");
                    return;
                }
            }
        }
        if (lower.equals("weather") || lower.equals("refresh weather")) {
            if (city.isEmpty()) {
                say("No city set yet. Say \"weather in London\" or tap the weather panel.");
            } else {
                fetchWeather();
                say("Refreshing the weather...");
            }
            return;
        }
if (handleSpotifyCommand(rawText)) {
    return;
}
        String reply = AppLauncher.handle(this, rawText);
        if (lower.equals("help")) {
            reply = reply + " Weather: say \"weather in London\".";
        }
        if (reply != null &&
            (reply.startsWith("I couldn't find an app called") ||
             reply.startsWith("I don't know that command yet"))) {
        setStatus("Connecting to TALENT CORE...");
        aiEngine.sendMessage(rawText, new AIEngine.Callback() {
            @Override
            public void onProgress(String partialResponse) {
                setStreamingStatus(partialResponse);
            }

            @Override
            public void onResponse(String response) {
                setStreamingStatus(response);
                if (speaker != null) speaker.speak(response);
            }

            @Override
            public void onError(String error) {
                say(error);
            }
        });
        return;
    }

    say(reply);
    }

   
private boolean handleSpotifyCommand(String rawText) {
    String command = rawText.toLowerCase(Locale.ROOT).trim();

    if (command.equals("open spotify")) {
        Intent launchIntent =
                getPackageManager().getLaunchIntentForPackage("com.spotify.music");

        if (launchIntent == null) {
            setStatus("Spotify isn't installed on this phone.");
            return true;
        }

        try {
            startActivity(launchIntent);
            setStatus("Opening Spotify.");
        } catch (ActivityNotFoundException error) {
            setStatus("Android couldn't open Spotify.");
        }
        return true;
    }

    String prefix = "play ";
    String suffix = " on spotify";

    if (command.startsWith(prefix) && command.endsWith(suffix)) {
        String trimmed = rawText.trim();
        String song = trimmed
                .substring(prefix.length(), trimmed.length() - suffix.length())
                .trim();

        if (song.isEmpty()) {
            setStatus("Say “play” followed by a song name, then “on Spotify”.");
            return true;
        }

        Uri searchUri = Uri.parse(
                "https://open.spotify.com/search/" + Uri.encode(song)
        );

        try {
            startActivity(new Intent(Intent.ACTION_VIEW, searchUri));
            setStatus("Choose a track in Spotify and tap Play.");
        } catch (ActivityNotFoundException error) {
            setStatus("I couldn't open Spotify search.");
        }
        return true;
    }

    return false;
}
 @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (speaker != null) {
            speaker.shutdown();
        }
        if (aiEngine != null) {
            aiEngine.shutdown();
        }
        stopListening(); // never leave the microphone running
    }
}
