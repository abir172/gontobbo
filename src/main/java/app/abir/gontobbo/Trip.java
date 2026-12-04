package app.abir.gontobbo;

import android.app.*;
import android.content.*;
import android.location.*;
import android.media.*;
import android.os.*;
import java.util.Locale;

public class Trip extends Service implements LocationListener {
    static boolean active;
    static String status = "";
    private LocationManager gps;
    private double latitude, longitude;
    private int radius;
    private String name;
    private boolean arrived;
    private Ringtone tone;
    private Vibrator vibrator;
    private static final String CHANNEL = "trip";

    public void onCreate() {
        super.onCreate();
        gps = getSystemService(LocationManager.class);
        vibrator = getSystemService(Vibrator.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL, "যাত্রার অবস্থা", NotificationManager.IMPORTANCE_LOW));
    }

    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active) return START_NOT_STICKY;
        latitude = intent.getDoubleExtra("lat", 0);
        longitude = intent.getDoubleExtra("lon", 0);
        radius = intent.getIntExtra("radius", 500);
        name = intent.getStringExtra("name");
        status = "GPS সংকেতের অপেক্ষায়";
        active = true;
        startForeground(1, notification());
        try {
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 0, this);
        } catch (SecurityException | IllegalArgumentException e) {
            status = "GPS চালু করে লোকেশন অনুমতি দিন";
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        return new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(name).setContentText(status).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 1, new Intent(this, Main.class), flags))
            .addAction(new Notification.Action.Builder(null, "বন্ধ করুন", PendingIntent.getService(
                this, 2, new Intent(this, Trip.class).setAction("stop"), flags)).build()).build();
    }

    private void update(String message) {
        status = message;
        getSystemService(NotificationManager.class).notify(1, notification());
    }

    public void onLocationChanged(Location fix) {
        if (!active || arrived) return;
        if (SystemClock.elapsedRealtimeNanos() - fix.getElapsedRealtimeNanos() > 30000000000L ||
                !fix.hasAccuracy() || fix.getAccuracy() > radius) {
            update("আরও নির্ভুল GPS সংকেতের অপেক্ষায়");
            return;
        }
        float[] meters = new float[1];
        Location.distanceBetween(fix.getLatitude(), fix.getLongitude(), latitude, longitude, meters);
        if (meters[0] > radius) {
            update(String.format(Locale.forLanguageTag("bn"), "গন্তব্য %.1f কিমি দূরে", meters[0] / 1000));
            return;
        }
        arrived = true;
        gps.removeUpdates(this);
        update("উঠে পড়ুন! গন্তব্য কাছেই");
        tone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (tone != null) {
            tone.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            tone.setLooping(true);
            tone.play();
        }
        vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 700, 400}, 0),
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
    }

    public void onProviderDisabled(String provider) { if (!arrived) update("GPS বন্ধ আছে"); }
    public void onProviderEnabled(String provider) { if (!arrived) update("GPS সংকেতের অপেক্ষায়"); }
    public void onStatusChanged(String p, int s, Bundle b) {}
    public IBinder onBind(Intent intent) { return null; }
    public void onDestroy() {
        active = false;
        gps.removeUpdates(this);
        if (tone != null) tone.stop();
        vibrator.cancel();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
