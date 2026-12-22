package io.github.seijikohara.femto.data.common;

import android.location.Address;
import android.location.Geocoder;
import android.media.AudioManager;
import java.io.IOException;
import java.util.List;

/** Pre-Android 13 geocoding is synchronous. Both callers run on the IO dispatcher. */
public final class NougatPlatform {
    private NougatPlatform() {}

    public static List<Address> reverse(Geocoder service, double lat, double lon) throws IOException {
        return service.getFromLocation(lat, lon, 1);
    }

    public static List<Address> search(Geocoder service, String query) throws IOException {
        return service.getFromLocationName(query, 1);
    }

    public static boolean requestFocus(AudioManager audio, AudioManager.OnAudioFocusChangeListener listener) {
        return audio.requestAudioFocus(listener, AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    public static void abandonFocus(AudioManager audio, AudioManager.OnAudioFocusChangeListener listener) {
        audio.abandonAudioFocus(listener);
    }
}
