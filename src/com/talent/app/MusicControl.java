package com.talent.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.view.KeyEvent;

/**
 * Music commands.
 * 1) Media buttons (play, pause, next, previous) go to whatever music app
 *    is active, exactly like the buttons on your headphones.
 * 2) "play X on Spotify" opens Spotify's search. Spotify does not let other
 *    apps start a specific song, so you tap play yourself.
 * handle() returns null if the text is not a music command.
 */
public class MusicControl {

    private static final String SPOTIFY = "com.spotify.music";

    public static String handle(Activity activity, String text) {
        if (text.equals("play") || text.equals("play music")
                || text.equals("resume") || text.equals("resume music")) {
            return press(activity, KeyEvent.KEYCODE_MEDIA_PLAY, "Play");
        }
        if (text.equals("pause") || text.equals("pause music")
                || text.equals("stop music")) {
            return press(activity, KeyEvent.KEYCODE_MEDIA_PAUSE, "Pause");
        }
        if (text.equals("next") || text.equals("next song") || text.equals("next track")
                || text.equals("skip") || text.equals("skip song")) {
            return press(activity, KeyEvent.KEYCODE_MEDIA_NEXT, "Next song");
        }
        if (text.equals("previous") || text.equals("previous song")
                || text.equals("previous track")) {
            return press(activity, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous song");
        }

        String suffix = " on spotify";
        String query = null;
        if (text.startsWith("play ") && text.endsWith(suffix)) {
            query = text.substring(5, text.length() - suffix.length()).trim();
        } else if (text.startsWith("search spotify for ")) {
            query = text.substring("search spotify for ".length()).trim();
        }
        if (query != null) {
            return searchSpotify(activity, query);
        }
        return null;
    }

    /** Sends a media button press, like headphone buttons do. */
    private static String press(Activity activity, int keyCode, String niceName) {
        try {
            AudioManager audio =
                    (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
            return niceName + " sent to your music app. If nothing happened, "
                    + "start a song in your music app first.";
        } catch (Exception e) {
            return "I couldn't send the " + niceName + " button to your music app.";
        }
    }

    private static String searchSpotify(Activity activity, String query) {
        if (query.isEmpty()) {
            return "Tell me what to search for, like: play Imagine on Spotify.";
        }
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("spotify:search:" + Uri.encode(query)));
        intent.setPackage(SPOTIFY);
        try {
            activity.startActivity(intent);
            return "Searching Spotify for \"" + query + "\". Tap the song to play it.";
        } catch (ActivityNotFoundException e) {
            return "Spotify is not installed, or it can't open that search.";
        } catch (SecurityException e) {
            return "Android did not allow Talent to open Spotify.";
        }
    }
}
