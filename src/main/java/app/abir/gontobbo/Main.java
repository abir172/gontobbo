package app.abir.gontobbo;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
    private LinearLayout column;
    private EditText query;
    private TextView selected, status;
    private Button search, start, maps;
    private Spinner radius;
    private final int[] radii = {250, 500, 1000, 2000};
    private String name;
    private double lat, lon;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean searching;
    private final AlarmSound sample = new AlarmSound();
    private Button preview;
    private final Runnable stopSample = () -> sample.stop();
    private final Runnable refresh = new Runnable() {
        public void run() {
            boolean active = Trip.active;
            query.setEnabled(!active && !searching);
            search.setEnabled(!active && !searching);
            radius.setEnabled(!active);
            preview.setEnabled(!active);
            start.setEnabled(active || (!name.isEmpty() && !searching));
            start.setText(active ? "যাত্রা ও অ্যালার্ম বন্ধ করুন" :
                name.isEmpty() ? "অ্যালার্ম চালু করুন" : name + " · অ্যালার্ম চালু করুন");
            status.setText(active ? Trip.status : "যাত্রা শুরু করার আগে ফোনের অ্যালার্ম ভলিউম দেখে নিন।");
            handler.postDelayed(this, 500);
        }
    };

    public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("destination", MODE_PRIVATE);
        name = prefs.getString("name", "");
        lat = prefs.getFloat("lat", 0);
        lon = prefs.getFloat("lon", 0);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xfff3f7f3);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(22), dp(20), dp(22), dp(24));
        scroll.addView(column);
        setContentView(scroll);
        label("গন্তব্য", 36, true);
        label("কাছাকাছি পৌঁছালে অ্যালার্ম বাজবে।", 17, false);
        label("কোথায় নামবেন?", 20, true);
        query = new EditText(this);
        query.setSingleLine();
        query.setHint("জায়গার নাম বা অক্ষাংশ, দ্রাঘিমাংশ");
        column.addView(query);
        search = button("গন্তব্য খুঁজুন", v -> find());
        selected = label("", 16, false);
        maps = button("Google Maps-এ দেখুন", v -> {
            String link = "https://www.google.com/maps/search/?api=1&query=" + lat + "," + lon;
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
            catch (ActivityNotFoundException e) { notice("ম্যাপ খোলার জন্য একটি ব্রাউজার প্রয়োজন"); }
        });
        display();
        label("কত আগে ডাকবে?", 20, true);
        radius = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"২৫০ মিটার", "৫০০ মিটার", "১ কিলোমিটার", "২ কিলোমিটার"});
        radius.setAdapter(adapter);
        radius.setSelection(prefs.getInt("radius", 1));
        column.addView(radius, -1, dp(54));
        start = button("অ্যালার্ম চালু করুন", v -> {
            if (Trip.active) startService(new Intent(this, Trip.class).setAction("stop"));
            else if (!name.isEmpty() && !searching) begin();
        });
        start.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff176849));
        start.setTextColor(Color.WHITE);
        preview = button("অ্যালার্ম শুনে দেখুন", v -> {
            handler.removeCallbacks(stopSample);
            if (!sample.play(this)) notice("অ্যালার্মের শব্দ চালু করা যায়নি");
            handler.postDelayed(stopSample, 3000);
        });
        setVolumeControlStream(android.media.AudioManager.STREAM_ALARM);
        status = label("", 16, false);
        query.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void afterTextChanged(android.text.Editable s) {}
            public void onTextChanged(CharSequence s, int offset, int before, int count) {
                if (name.isEmpty()) return;
                name = "";
                prefs.edit().remove("name").apply();
                display();
                start.setEnabled(false);
            }
        });
    }

    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    private TextView label(String text, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(0xff173d33);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setPadding(0, dp(bold ? 14 : 7), 0, dp(7));
        column.addView(view);
        return view;
    }
    private Button button(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(text);
        button.setOnClickListener(listener);
        column.addView(button);
        return button;
    }
    private void notice(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private void display() {
        selected.setText(name.isEmpty() ? "" : "নির্বাচিত গন্তব্য · " + name);
        maps.setEnabled(!name.isEmpty());
    }
    private void choose(String place, double latitude, double longitude) {
        name = place;
        lat = latitude;
        lon = longitude;
        prefs.edit().putString("name", name).putFloat("lat", (float)lat).putFloat("lon", (float)lon).apply();
        display();
    }
    private void find() {
        String input = query.getText().toString().trim();
        if (input.isEmpty()) { query.setError("একটি জায়গার নাম লিখুন"); return; }
        String[] pair = input.split(",", -1);
        if (pair.length == 2) {
            try {
                double a = Double.parseDouble(pair[0]), b = Double.parseDouble(pair[1]);
                if (Math.abs(a) <= 90 && Math.abs(b) <= 180) choose(input, a, b);
                else query.setError("স্থানাঙ্ক সঠিক নয়");
                return;
            } catch (NumberFormatException ignored) { /* Place names may contain commas. */ }
        }
        searching = true;
        query.setEnabled(false);
        search.setEnabled(false);
        search.setText("খোঁজা হচ্ছে…");
        worker.execute(() -> {
            List<Address> found = null;
            try { found = new Geocoder(this, Locale.getDefault()).getFromLocationName(input, 6); }
            catch (Exception ignored) { /* Coordinates work without a geocoder. */ }
            final List<Address> results = found;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                searching = false;
                search.setText("গন্তব্য খুঁজুন");
                if (results == null || results.isEmpty()) {
                    query.setError("খুঁজে পাওয়া যায়নি। এলাকা যোগ করুন বা Google Maps থেকে স্থানাঙ্ক দিন।");
                    return;
                }
                String[] places = new String[results.size()];
                for (int i = 0; i < places.length; i++) {
                    Address a = results.get(i);
                    places[i] = a.getAddressLine(0);
                    if (places[i] == null) places[i] = input + " (" + a.getLatitude() + ", " + a.getLongitude() + ")";
                }
                new AlertDialog.Builder(this).setTitle("গন্তব্য বেছে নিন").setItems(places, (d, i) -> {
                    Address a = results.get(i);
                    choose(places[i], a.getLatitude(), a.getLongitude());
                }).show();
            });
        });
    }
    private void begin() {
        ArrayList<String> permissions = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!permissions.isEmpty()) { requestPermissions(permissions.toArray(new String[0]), 1); return; }
        launch();
    }
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != 1 || results.length == 0) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) launch();
        else notice("অ্যাপের লোকেশন অনুমতিতে সুনির্দিষ্ট অবস্থান চালু করুন");
    }
    private void launch() {
        if (name.isEmpty() || Trip.active) return;
        sample.stop();
        if (!getSystemService(LocationManager.class).isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            new AlertDialog.Builder(this).setMessage("যাত্রা শুরু করতে ফোনের GPS চালু করুন।")
                .setPositiveButton("সেটিংস খুলুন", (d,i) -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                .setNegativeButton("পরে", null).show();
            return;
        }
        int index = radius.getSelectedItemPosition();
        prefs.edit().putInt("radius", index).apply();
        startForegroundService(new Intent(this, Trip.class).putExtra("lat", lat)
            .putExtra("lon", lon).putExtra("name", name).putExtra("radius", radii[index]));
    }
    protected void onResume() { super.onResume(); refresh.run(); }
    protected void onPause() {
        handler.removeCallbacks(refresh);
        handler.removeCallbacks(stopSample);
        sample.stop();
        super.onPause();
    }
    protected void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
}
