package com.talent.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;

/**
 * Sets your school (one search on OpenStreetMap's Nominatim service) and opens
 * the school map. The area is saved on this phone.
 */
public class SchoolMap {

    public interface Output {
        void onStatus(String message);
    }

    private final Activity activity;
    private final Output output;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean busy = false;

    public SchoolMap(Activity a, Output o) {
        activity = a;
        output = o;
        prefs = a.getSharedPreferences("talent", Activity.MODE_PRIVATE);
    }

    private boolean hasSchool() {
        return !prefs.getString("school_south", "").isEmpty();
    }

    /** Returns a message if the command was ours, or null if it was not. */
    public String handleCommand(String lower) {
        String[] setPrefixes = {"set my school to ", "set school to ", "my school is "};
        for (String p : setPrefixes) {
            if (lower.startsWith(p)) {
                String query = lower.substring(p.length()).trim();
                if (!query.isEmpty()) {
                    findSchool(query);
                    return "Searching for " + query + "...";
                }
            }
        }

        String t = lower.replaceAll("[^a-z ]", "").replaceAll("\\s+", " ").trim();

        if (t.equals("set school") || t.equals("set my school") || t.equals("change school")
                || t.equals("change my school")) {
            showSetDialog();
            return "Tell me your school's name and city.";
        }
        if (t.equals("forget my school") || t.equals("remove my school")
                || t.equals("clear school")) {
            prefs.edit().remove("school_name").remove("school_lat").remove("school_lon")
                    .remove("school_south").remove("school_north").remove("school_west")
                    .remove("school_east").apply();
            return "School removed. Your pins stay saved on the map page.";
        }
        if (t.equals("school map") || t.equals("show school map") || t.equals("open school map")
                || t.equals("show my school map") || t.equals("open my school map")
                || t.equals("my school map") || t.equals("show my school")
                || t.equals("open my school") || t.equals("map of my school")
                || t.equals("show the school map") || t.equals("school")) {
            if (!hasSchool()) {
                showSetDialog();
                return "I need to know your school first. Tell me its name and city.";
            }
            openMap();
            return "Opening your school map...";
        }
        return null;
    }

    private void openMap() {
        activity.startActivity(new Intent(activity, MapActivity.class));
    }

    private void showSetDialog() {
        final EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint("e.g. University of Ghana, Legon, Accra");
        new AlertDialog.Builder(activity)
                .setTitle("Your school")
                .setMessage("Type your school's name with its city and country. Talent "
                        + "sends this text once to OpenStreetMap's search service to find "
                        + "the place, then shows OpenStreetMap map tiles of that area. "
                        + "Nothing else is sent, and the result is saved on this phone.")
                .setView(input)
                .setPositiveButton("Find", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String query = input.getText().toString().trim();
                        if (query.isEmpty()) {
                            output.onStatus("Please type your school's name first.");
                        } else {
                            findSchool(query);
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------------------------------------------------------------
    // Finding the school
    // ---------------------------------------------------------------
    private void findSchool(final String query) {
        if (busy) {
            output.onStatus("Still searching. One moment.");
            return;
        }
        busy = true;
        output.onStatus("Searching for " + query + "...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                String foundName = null;
                try {
                    foundName = search(query);
                    if (foundName == null) {
                        error = "I couldn't find that place. Try adding the city and country.";
                    }
                } catch (UnknownHostException e) {
                    error = "I need an internet connection to find your school.";
                } catch (SocketTimeoutException e) {
                    error = "The search timed out. Try again.";
                } catch (Exception e) {
                    error = "The school search failed (" + e.getClass().getSimpleName() + ").";
                }

                final String finalError = error;
                final String finalName = foundName;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (finalError != null) {
                            output.onStatus(finalError);
                        } else {
                            output.onStatus("School set to " + finalName
                                    + ". Opening your map...");
                            openMap();
                        }
                    }
                });
            }
        }).start();
    }

    /** Looks the place up and saves it. Returns its name, or null if not found. */
    private String search(String query) throws Exception {
        String address = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q="
                + URLEncoder.encode(query, "UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        String body;
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", TileProxy.USER_AGENT);
            c.setRequestProperty("Accept-Language", "en");
            int status = c.getResponseCode();
            if (status != 200) {
                throw new Exception("HTTP " + status);
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            body = sb.toString();
        } finally {
            c.disconnect();
        }

        JSONArray results = new JSONArray(body);
        if (results.length() == 0) {
            return null;
        }
        JSONObject o = results.getJSONObject(0);
        double lat = Double.parseDouble(o.getString("lat"));
        double lon = Double.parseDouble(o.getString("lon"));
        double south = lat, north = lat, west = lon, east = lon;
        JSONArray bb = o.optJSONArray("boundingbox");
        if (bb != null && bb.length() == 4) {
            south = Double.parseDouble(bb.getString(0));
            north = Double.parseDouble(bb.getString(1));
            west = Double.parseDouble(bb.getString(2));
            east = Double.parseDouble(bb.getString(3));
        }

        String name = o.optString("name", "").trim();
        if (name.isEmpty()) {
            name = o.optString("display_name", "").split(",")[0].trim();
        }
        if (name.isEmpty()) {
            name = query;
        }

        // The map area: around the school, at least about 700 m wide, at most about 6 km.
        double cLat = (south + north) / 2;
        double cLon = (west + east) / 2;
        double cos = Math.max(0.2, Math.cos(Math.toRadians(cLat)));
        double hLat = Math.min(Math.max((north - south) / 2 + 0.002, 0.0035), 0.03);
        double hLon = Math.min(Math.max((east - west) / 2 + 0.002, 0.0035 / cos), 0.03 / cos);

        prefs.edit()
                .putString("school_name", name)
                .putString("school_lat", Double.toString(lat))
                .putString("school_lon", Double.toString(lon))
                .putString("school_south", Double.toString(cLat - hLat))
                .putString("school_north", Double.toString(cLat + hLat))
                .putString("school_west", Double.toString(cLon - hLon))
                .putString("school_east", Double.toString(cLon + hLon))
                .apply();
        return name;
    }
}
