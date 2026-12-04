package app.abir.gontobbo;

import android.content.Context;
import android.media.*;
import android.net.Uri;

final class AlarmSound {
    static final AudioAttributes ATTRIBUTES = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private Ringtone tone;
    private MediaPlayer fallback;

    boolean play(Context context) {
        stop();
        try {
            Uri uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM);
            if (uri != null) tone = RingtoneManager.getRingtone(context, uri);
            if (tone != null) {
                tone.setAudioAttributes(ATTRIBUTES);
                tone.setLooping(true);
                tone.play();
                if (tone.isPlaying()) return true;
            }
        } catch (RuntimeException ignored) { /* Try the packaged sound. */ }
        stop();
        try {
            fallback = MediaPlayer.create(context, R.raw.arrival, ATTRIBUTES, AudioManager.AUDIO_SESSION_ID_GENERATE);
            if (fallback == null) return false;
            fallback.setLooping(true);
            fallback.start();
            return true;
        } catch (RuntimeException error) {
            stop();
            return false;
        }
    }

    void stop() {
        if (tone != null) { tone.stop(); tone = null; }
        if (fallback != null) { fallback.release(); fallback = null; }
    }
}
