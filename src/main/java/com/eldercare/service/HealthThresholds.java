package com.eldercare.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Warning thresholds for health measurements (business spec, section 4.8).
 * <pre>
 * Heart rate     &lt; 50 or &gt; 120 bpm
 * Systolic BP    &lt; 90 or &gt;= 180 mmHg
 * Diastolic BP   &gt;= 110 mmHg
 * SpO2           &lt; 92 %
 * Temperature    &lt; 35.5 or &gt;= 38.0 °C
 * Blood glucose  &lt; 70 or &gt; 250 mg/dL
 * </pre>
 */
public final class HealthThresholds {
    private HealthThresholds() {}

    /** The measurements of one reading that are outside the thresholds, keyed like the reading (heart, spo...). */
    public static Map<String, Boolean> flags(Map<String, Object> reading) {
        var flags = new LinkedHashMap<String, Boolean>();
        flag(flags, "heart", reading, 50, 120, false);
        flag(flags, "systolic", reading, 90, 180, true);
        flag(flags, "diastolic", reading, null, 110, true);
        flag(flags, "spo", reading, 92, null, false);
        flag(flags, "temperature", reading, 35.5, 38.0, true);
        flag(flags, "glucose", reading, 70, 250, false);
        return flags;
    }

    /** Flags a value below {@code low}, or above {@code high} (at or above when {@code highInclusive}). */
    private static void flag(Map<String, Boolean> flags, String key, Map<String, Object> reading,
                             Number low, Number high, boolean highInclusive) {
        if (!(reading.get(key) instanceof BigDecimal value)) {
            return;
        }
        double v = value.doubleValue();
        boolean tooLow = low != null && v < low.doubleValue();
        boolean tooHigh = high != null && (highInclusive ? v >= high.doubleValue() : v > high.doubleValue());
        if (tooLow || tooHigh) {
            flags.put(key, true);
        }
    }
}
