package app.arana.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PERF-20: the FX thread's sampler is off unless asked, and a stall reads as its stack. */
class StallSamplerTest {

    @Test
    void offUnlessAskedAndTheThresholdIsReadAsMilliseconds() {
        assertNull(StallSampler.threshold(null, null));
        assertEquals(StallSampler.DEFAULT_THRESHOLD_MS, StallSampler.threshold("", null));
        assertEquals(250L, StallSampler.threshold("250", null));
        assertEquals(800L, StallSampler.threshold(null, "800"));
        assertEquals(250L, StallSampler.threshold("250", "800"), "the property before the variable");
        assertEquals(StallSampler.DEFAULT_THRESHOLD_MS, StallSampler.threshold("soon", null));
    }

    @Test
    void aStallReadsAsTheFxThreadsStack() {
        String line = StallSampler.describe(900, new Throwable().getStackTrace());
        assertTrue(line.startsWith("The FX thread has not answered for 900 ms"), line);
        assertTrue(line.contains("at app.arana.ui.StallSamplerTest.aStallReadsAsTheFxThreadsStack"), line);
    }
}
