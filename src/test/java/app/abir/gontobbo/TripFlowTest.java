package app.abir.gontobbo;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.*;
import android.location.Location;
import android.os.*;
import android.widget.*;
import android.view.View;
import android.view.ViewGroup;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class TripFlowTest {
    @Test public void tripSurvivesServiceRecreationAndStopClearsIt() {
        ServiceController<Trip> controller = Robolectric.buildService(Trip.class).create();
        Trip service = controller.get();
        Intent start = new Intent().putExtra("name", "Station").putExtra("lat", 23.7)
            .putExtra("lon", 90.4).putExtra("radius", 500);
        assertEquals(Service.START_STICKY, service.onStartCommand(start, 0, 1));
        controller.destroy();
        controller = Robolectric.buildService(Trip.class).create();
        service = controller.get();
        assertEquals(Service.START_STICKY, service.onStartCommand(null, 0, 2));
        Location fix = new Location("gps");
        fix.setLatitude(23.8);
        fix.setLongitude(90.4);
        fix.setAccuracy(5);
        fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        service.onLocationChanged(fix);
        assertTrue(Trip.status.contains("কিমি"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(32));
        assertTrue(Trip.status.contains("হারিয়েছে"));
        fix.setLatitude(23.7);
        fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        service.onLocationChanged(fix);
        assertTrue(service.getSharedPreferences("activeTrip", 0).getBoolean("arrived", false));
        controller.destroy();
        controller = Robolectric.buildService(Trip.class).create();
        service = controller.get();
        service.onStartCommand(null, 0, 3);
        assertTrue(Trip.status.contains("কাছেই"));
        Notification notification = shadowOf(service.getSystemService(NotificationManager.class)).getNotification(1);
        assertNotNull(notification.publicVersion);
        Intent stop = shadowOf(notification.publicVersion.actions[0].actionIntent).getSavedIntent();
        assertEquals("stop", stop.getAction());
        service.onStartCommand(stop, 0, 4);
        assertTrue(service.getSharedPreferences("activeTrip", 0).getAll().isEmpty());
        controller.destroy();
    }

    private static <T extends View> T find(View view, Class<T> type, String label) {
        if (type.isInstance(view) && (label == null || ((TextView)view).getText().toString().contains(label)))
            return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) {
                T result = find(group.getChildAt(i), type, label);
                if (result != null) return result;
            }
        }
        return null;
    }

    @Test public void editingDestinationImmediatelyDisarmsPreviousChoice() {
        Main activity = Robolectric.buildActivity(Main.class).setup().get();
        View root = activity.getWindow().getDecorView();
        EditText input = find(root, EditText.class, null);
        input.setText("23.7,90.4");
        find(root, Button.class, "গন্তব্য খুঁজুন").performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(501));
        Button start = find(root, Button.class, "অ্যালার্ম চালু করুন");
        assertTrue(start.isEnabled());
        input.setText("Another station");
        assertFalse(start.isEnabled());
        assertFalse(activity.getSharedPreferences("destination", 0).contains("name"));
    }
}
