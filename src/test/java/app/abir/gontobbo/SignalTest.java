package app.abir.gontobbo;

import org.junit.Test;
import static org.junit.Assert.*;

public class SignalTest {
    @Test public void rejectsMissingFutureAndExpiredFixes() {
        assertFalse(Signal.fresh(60_000, -1));
        assertFalse(Signal.fresh(60_000, 60_001));
        assertFalse(Signal.fresh(60_000, 30_000));
        assertTrue(Signal.fresh(60_000, 30_001));
    }
    @Test public void arrivalIncludesTheBoundaryAtEverySupportedRadius() {
        for (int radius : new int[]{250, 500, 1000, 2000}) {
            assertTrue(Signal.withinRadius(0, radius));
            assertTrue(Signal.withinRadius(radius, radius));
            assertFalse(Signal.withinRadius(radius + 0.1f, radius));
        }
    }
}
