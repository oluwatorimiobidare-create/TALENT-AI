package com.talent.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.Settings;

import java.util.List;
import java.util.Locale;

/**
 * Understands "open ..." commands and opens apps or settings screens using
 * Android's normal launching methods. It only OPENS screens: you tap
 * everything yourself. Every method returns a message to show on screen.
 */
public class AppLauncher {

    // {settings action, nice name, alias1, alias2, ...}
    private static final String[][] SETTINGS = {
            {Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings", "wifi", "wi fi"},
            {Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings", "bluetooth"},
            {Settings.ACTION_DISPLAY_SETTINGS, "Display settings", "display", "brightness"},
            {Settings.ACTION_SOUND_SETTINGS, "Sound settings", "sound", "volume"},
            {Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location settings", "location"},
            {Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Airplane mode settings",
                    "airplane mode", "airplane", "flight mode"},
            {Settings.ACTION_BATTERY_SAVER_SETTINGS, "Battery saver settings",
                    "battery", "battery saver"},
            {Settings.ACTION_DATE_SETTINGS, "Date and time settings", "date and time"},
            {Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "Storage settings", "storage"},
            {Settings.ACTION_APPLICATION_SETTINGS, "Apps settings", "apps"},
            {Settings.ACTION_WIRELESS_SETTINGS, "Network settings",
                    "network", "mobile network"},
            {Settings.ACTION_PRIVACY_SETTINGS, "Privacy settings", "privacy"},
            {Settings.ACTION_SECURITY_SETTINGS, "Security settings", "security"},
    };

    // {package name, nice name, alias1, alias2, ...}
    private static final String[][] KNOWN_APPS = {
            {"com.google.android.youtube", "YouTube", "youtube", "you tube"},
            {"com.whatsapp", "WhatsApp", "whatsapp", "whats app"},
            {"com.android.chrome", "Chrome", "chrome", "google chrome"},
            {"com.google.android.gm", "Gmail", "gmail", "google mail"},
            {"com.android.vending", "Play Store", "play store", "google play"},
    };

    // {Android app category, nice name, alias1, alias2, ...}
    private static final String[][] CATEGORY_APPS = {
            {Intent.CATEGORY_APP_BROWSER, "Browser", "browser", "web browser"},
            {Intent.CATEGORY_APP_CALCULATOR, "Calculator", "calculator"},
            {Intent.CATEGORY_APP_CALENDAR, "Calendar", "calendar"},
            {Intent.CATEGORY_APP_CONTACTS, "Contacts", "contacts"},
            {Intent.CATEGORY_APP_EMAIL, "Email", "email", "mail"},
            {Intent.CATEGORY_APP_GALLERY, "Gallery", "gallery", "photos"},
            {Intent.CATEGORY_APP_MAPS, "Maps", "maps", "map"},
            {Intent.CATEGORY_APP_MESSAGING, "Messages", "messages", "messaging", "sms"},
            {Intent.CATEGORY_APP_MUSIC, "Music", "music"},
    };

    private static final String HELP =
            "I can open apps by name (open Chrome, open Spotify), Camera, Calculator, "
            + "Phone, Messages, Maps and more, plus settings screens: Wi-Fi, Bluetooth, "
            + "display, sound, location, battery, storage, notifications. "
            + "Music: play, pause, next, or play SONG on Spotify. I only open screens. You tap everything yourself.";

    /** Main entry point. Returns the message to show the person. */
    public static String handle(Activity activity, String rawText) {
        String text = normalize(rawText);

        if (text.equals("help") || text.equals("what can you do")) {
            return HELP;
        }

        String music = MusicControl.handle(activity, text);
        if (music != null) {
            return music;
        }
        // Pull out the target after a leading word like "open".
        String target = null;
        String[] starters = {"open ", "launch ", "start ", "go to ", "show "};
        for (String starter : starters) {
            if (text.startsWith(starter)) {
                target = text.substring(starter.length()).trim();
                break;
            }
        }
        if (target == null || target.isEmpty()) {
            return "I don't know that command yet. Try \"open Chrome\", "
                    + "\"open Wi-Fi settings\", or say \"help\".";
        }

        // 1) Settings screens
        boolean saidSettings = false;
        String name = target;
        if (name.equals("settings") || name.equals("setting")) {
            return start(activity, new Intent(Settings.ACTION_SETTINGS), "Settings");
        }
        if (name.endsWith(" settings")) {
            name = name.substring(0, name.length() - " settings".length()).trim();
            saidSettings = true;
        } else if (name.endsWith(" setting")) {
            name = name.substring(0, name.length() - " setting".length()).trim();
            saidSettings = true;
        }

        for (String[] row : SETTINGS) {
            if (matches(name, row)) {
                return start(activity, new Intent(row[0]), row[1]);
            }
        }
        if (name.equals("notifications") || name.equals("notification")) {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName());
            return start(activity, intent, "Talent's notification settings");
        }
        if ((name.equals("talent") && saidSettings) || name.equals("app info")) {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.getPackageName(), null));
            return start(activity, intent, "Talent's app info");
        }
        if (saidSettings) {
            return "I don't know a settings screen called \"" + name
                    + "\". Say \"help\" to see the ones I can open.";
        }

        // 2) Camera and Phone (dialer)
        if (target.equals("camera")) {
            return start(activity,
                    new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera");
        }
        if (target.equals("phone") || target.equals("dialer")) {
            // ACTION_DIAL only opens the dialer. It never places a call.
            return start(activity, new Intent(Intent.ACTION_DIAL), "Phone");
        }

        // 3) Well-known apps by package name
        for (String[] row : KNOWN_APPS) {
            if (matches(target, row)) {
                Intent launch = activity.getPackageManager()
                        .getLaunchIntentForPackage(row[0]);
                if (launch == null) {
                    return row[1] + " is not installed on this phone (or it can't be opened).";
                }
                return start(activity, launch, row[1]);
            }
        }

        // 4) Standard app categories (the phone's default app for each job)
        for (String[] row : CATEGORY_APPS) {
            if (matches(target, row)) {
                Intent intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, row[0]);
                return start(activity, intent, row[1]);
            }
        }

        // 5) Any installed app, found by its name
        return openByLabel(activity, target);
    }

    /** Looks through launchable apps for one whose name matches. */
    private static String openByLabel(Activity activity, String target) {
        String wanted = target.replace(" ", "");
        if (wanted.length() < 3) {
            return "I couldn't find an app called \"" + target + "\".";
        }

        PackageManager pm = activity.getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(mainIntent, 0);

        ResolveInfo exact = null;
        ResolveInfo partial = null;
        for (ResolveInfo app : apps) {
            String label = normalize(app.loadLabel(pm).toString()).replace(" ", "");
            if (label.equals(wanted)) {
                exact = app;
                break;
            }
            if (partial == null && label.contains(wanted)) {
                partial = app;
            }
        }

        ResolveInfo found = (exact != null) ? exact : partial;
        if (found == null) {
            return "I couldn't find an app called \"" + target
                    + "\" on this phone. Is it installed?";
        }

        String niceName = found.loadLabel(pm).toString();
        Intent launch = pm.getLaunchIntentForPackage(found.activityInfo.packageName);
        if (launch == null) {
            return niceName + " is installed, but Android won't let me open it.";
        }
        return start(activity, launch, niceName);
    }

    /** Starts an activity and turns any failure into a clear message. */
    private static String start(Activity activity, Intent intent, String niceName) {
        try {
            activity.startActivity(intent);
            return "Opening " + niceName + "...";
        } catch (ActivityNotFoundException e) {
            return "I couldn't find an app on this phone to open " + niceName + ".";
        } catch (SecurityException e) {
            return "Android did not allow Talent to open " + niceName + ".";
        }
    }

    /** True if the target equals one of the aliases (they start at index 2). */
    private static boolean matches(String target, String[] row) {
        for (int i = 2; i < row.length; i++) {
            if (target.equals(row[i])) {
                return true;
            }
        }
        return false;
    }

    /** Lowercase, punctuation to spaces, squash extra spaces. */
    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
