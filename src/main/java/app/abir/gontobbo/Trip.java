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
    private final AlarmSound sound = new AlarmSound();
    private SharedPreferences session;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long started, lastFix;
    private boolean warned;
    private String lastFixTime = "";
    private final Runnable watchdog = new Runnable() {
        public void run() {
            if (!active || arrived) return;
            if (!Signal.fresh(SystemClock.elapsedRealtime(), lastFix >= 0 ? lastFix : started)) {
                update(lastFix < 0 ? "GPS অবস্থান পাওয়া যাচ্ছে না" : "GPS সংকেত হারিয়েছে · শেষ অবস্থান " + lastFixTime);
                if (!warned) {
                    vibrator.vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE), AlarmSound.ATTRIBUTES);
                    warned = true;
                }
            }
            handler.postDelayed(this, 2000);
        }
    };
    private Vibrator vibrator;
    private static final String CHANNEL = "trip";

    public void onCreate() {
        super.onCreate();
        session = getSharedPreferences("activeTrip", MODE_PRIVATE);
        gps = getSystemService(LocationManager.class);
        vibrator = getSystemService(Vibrator.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL, "যাত্রার অবস্থা", NotificationManager.IMPORTANCE_LOW));
    }

    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && "stop".equals(intent.getAction())) {
            session.edit().clear().commit();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active) return START_STICKY;
        if (intent != null && intent.hasExtra("name")) {
            session.edit().clear().putString("name", intent.getStringExtra("name"))
                .putLong("lat", Double.doubleToLongBits(intent.getDoubleExtra("lat", 0)))
                .putLong("lon", Double.doubleToLongBits(intent.getDoubleExtra("lon", 0)))
                .putInt("radius", intent.getIntExtra("radius", 500)).commit();
        }
        if (!session.contains("name")) { stopSelf(); return START_NOT_STICKY; }
        latitude = Double.longBitsToDouble(session.getLong("lat", 0));
        longitude = Double.longBitsToDouble(session.getLong("lon", 0));
        radius = session.getInt("radius", 500);
        name = session.getString("name", "");
        started = SystemClock.elapsedRealtime();
        lastFix = -1;
        status = "GPS সংকেতের অপেক্ষায়";
        try {
            startForeground(1, notification());
            active = true;
            if (session.getBoolean("arrived", false)) ring();
            else {
                gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 0, this);
                watchdog.run();
            }
        } catch (SecurityException | IllegalArgumentException e) {
            status = "GPS চালু করে লোকেশন অনুমতি দিন";
            session.edit().clear().commit();
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private Notification notification() {
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle("গন্তব্য").setContentText(arrived ? "উঠে পড়ুন! গন্তব্য কাছেই" : "যাত্রা চলছে")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 1, new Intent(this, Main.class), flags))
            .addAction(new Notification.Action.Builder(null, "বন্ধ করুন", PendingIntent.getService(
                this, 2, new Intent(this, Trip.class).setAction("stop"), flags)).build());
        Notification lockScreen = builder.build();
        return builder.setContentTitle(name).setContentText(status)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(lockScreen).build();
    }

    private void update(String message) {
        if (message.equals(status)) return;
        status = message;
        getSystemService(NotificationManager.class).notify(1, notification());
    }

    public void onLocationChanged(Location fix) {
        if (!active || arrived) return;
        long stamp = fix.getElapsedRealtimeNanos() / 1_000_000;
        if (!Signal.fresh(SystemClock.elapsedRealtime(), stamp) ||
                !fix.hasAccuracy() || fix.getAccuracy() > radius) {
            if (!warned) update("আরও নির্ভুল GPS সংকেতের অপেক্ষায়");
            return;
        }
        lastFix = stamp;
        warned = false;
        lastFixTime = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(fix.getTime()));
        float[] meters = new float[1];
        Location.distanceBetween(fix.getLatitude(), fix.getLongitude(), latitude, longitude, meters);
        if (!Signal.withinRadius(meters[0], radius)) {
            update(String.format(Locale.forLanguageTag("bn"), "গন্তব্য %.1f কিমি দূরে · %s", meters[0] / 1000, lastFixTime));
            return;
        }
        session.edit().putBoolean("arrived", true).commit();
        gps.removeUpdates(this);
        ring();
    }

    private void ring() {
        arrived = true;
        handler.removeCallbacks(watchdog);
        boolean playing = sound.play(this);
        update(playing ? "উঠে পড়ুন! গন্তব্য কাছেই" : "গন্তব্য কাছেই · শব্দ চালু করা যায়নি");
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
        handler.removeCallbacks(watchdog);
        sound.stop();
        vibrator.cancel();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
