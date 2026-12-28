package com.talent.app;

import android.os.Handler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;

/**
 * Looks up current weather for a city using Open-Meteo (free, no account,
 * no API key). Runs on a background thread, then reports on the main thread.
 */
public class WeatherService {

    public interface Listener {
        void onWeather(Result result);
    }

    public static class Result {
        public boolean ok = false;
        public String message = "";
        public String city = "";
        public float tempC = 0;
        public int humidity = -1;
        public float windKmh = 0;
        public int code = -1;
        public String description = "";
    }

    public static void fetch(final String city, final Handler mainHandler,
                             final Listener listener) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Result result = load(city);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onWeather(result);
                    }
                });
            }
        }).start();
    }

    private static Result load(String city) {
        Result r = new Result();
        try {
            // Step 1: city name -> latitude and longitude.
            String geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name="
                    + URLEncoder.encode(city, "UTF-8")
                    + "&count=1&language=en&format=json";
            JSONObject geo = new JSONObject(download(geoUrl));
            JSONArray results = geo.optJSONArray("results");
            if (results == null || results.length() == 0) {
                r.message = "City not found: " + city;
                return r;
            }
            JSONObject place = results.getJSONObject(0);
            double lat = place.getDouble("latitude");
            double lon = place.getDouble("longitude");
            r.city = place.optString("name", city);

            // Step 2: current weather for those coordinates.
            String url = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
                    + "&longitude=" + lon
                    + "&current=temperature_2m,relative_humidity_2m,"
                    + "wind_speed_10m,weather_code&timezone=auto";
            JSONObject cur = new JSONObject(download(url)).getJSONObject("current");
            r.tempC = (float) cur.getDouble("temperature_2m");
            r.humidity = cur.optInt("relative_humidity_2m", -1);
            r.windKmh = (float) cur.optDouble("wind_speed_10m", 0);
            r.code = cur.optInt("weather_code", -1);
            r.description = describe(r.code);
            r.ok = true;
        } catch (UnknownHostException e) {
            r.message = "No internet connection.";
        } catch (SocketTimeoutException e) {
            r.message = "The weather service timed out.";
        } catch (Exception e) {
            r.message = "Weather unavailable (" + e.getClass().getSimpleName() + ").";
        }
        return r;
    }

    private static String download(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "Talent/1.0");
        try {
            int status = c.getResponseCode();
            if (status != 200) {
                throw new IOException("HTTP " + status);
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    /** Turns a WMO weather code into words. */
    private static String describe(int code) {
        switch (code) {
            case 0: return "Clear sky";
            case 1: return "Mostly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45: case 48: return "Fog";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: case 63: case 65: return "Rain";
            case 66: case 67: return "Freezing rain";
            case 71: case 73: case 75: return "Snow";
            case 77: return "Snow grains";
            case 80: case 81: case 82: return "Rain showers";
            case 85: case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96: case 99: return "Thunderstorm, hail";
            default: return "Unknown";
        }
    }
}
