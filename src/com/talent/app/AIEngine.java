package com.talent.app;

import android.os.Handler;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AIEngine {
    public interface Callback {
        void onProgress(String fullText);
        void onResponse(String response);
        void onError(String error);
    }

    private static final String ENDPOINT = "http://127.0.0.1:8788/chat/stream";
    private final Handler mainHandler;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public AIEngine(Handler handler) { mainHandler = handler; }

    public void sendMessage(final String message, final Callback callback) {
        executor.execute(new Runnable() {
            @Override public void run() {
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
                    connection.setRequestMethod("POST");
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(90000);
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", "application/json");
                    connection.setRequestProperty("Accept", "text/event-stream");

                    JSONObject request = new JSONObject();
                    request.put("message", message);
                    OutputStream output = connection.getOutputStream();
                    output.write(request.toString().getBytes("UTF-8"));
                    output.flush();
                    output.close();

                    int status = connection.getResponseCode();
                    InputStream stream = status >= 200 && status < 300
                            ? connection.getInputStream() : connection.getErrorStream();
                    if (stream == null) throw new IOException("Empty server response");

                    BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
                    StringBuilder full = new StringBuilder();
                    String line;
                    boolean completed = false;
                    while ((line = reader.readLine()) != null) {
                        if (!line.startsWith("data:")) continue;
                        String payload = line.substring(5).trim();
                        if (payload.length() == 0) continue;
                        JSONObject packet = new JSONObject(payload);
                        if (packet.has("error")) throw new IOException(packet.optString("error"));
                        String piece = packet.optString("text", "");
                        if (piece.length() > 0) {
                            full.append(piece);
                            final String snapshot = full.toString();
                            mainHandler.post(new Runnable() {
                                @Override public void run() { callback.onProgress(snapshot); }
                            });
                        }
                        if (packet.optBoolean("done", false)) { completed = true; break; }
                    }
                    reader.close();
                    if (status < 200 || status >= 300) throw new IOException("Backend HTTP " + status);
                    if (!completed || full.length() == 0) throw new IOException("Stream ended before completion");

                    final String answer = full.toString().trim();
                    mainHandler.post(new Runnable() {
                        @Override public void run() { callback.onResponse(answer); }
                    });
                } catch (Exception error) {
                    final String message = "AI connection error: " +
                            (error.getMessage() == null ? "unknown error" : error.getMessage());
                    mainHandler.post(new Runnable() {
                        @Override public void run() { callback.onError(message); }
                    });
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }
        });
    }

    public void shutdown() { executor.shutdownNow(); }
}
