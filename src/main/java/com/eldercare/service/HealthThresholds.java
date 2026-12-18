package com.eldercare.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Warning thresholds for health measurements (business spec, section 4.8).
 * <pre>
 * Heart rate     &lt; 60 or &gt; 100 bpm
 * Systolic BP    &lt; 90 or &gt;= 140 mmHg
 * Diastolic BP   &lt; 60 or &gt;= 90 mmHg
 * SpO2           &lt; 95 %
 * Temperature    &lt; 36.0 or &gt; 37.5 °C
 * Blood glucose  &lt; 70 or &gt;= 200 mg/dL
 * </pre>
 */
public final class HealthThresholds {
    private HealthThresholds() {}

    /** The measurements of one reading that are outside the thresholds, keyed like the reading (heart, spo...). */
    public static Map<String, Boolean> flags(Map<String, Object> reading) {
        var flags = new LinkedHashMap<String, Boolean>();
        labels(reading).forEach((key, dir) -> {
            if (!"pressure".equals(key)) {
                flags.put(key, true);
            }
        });
        return flags;
    }

    /** Direction label ("Cao" or "Thấp") for each out-of-range measurement, plus combined "pressure". */
    public static Map<String, String> labels(Map<String, Object> reading) {
        var labels = new LinkedHashMap<String, String>();
        label(labels, "heart", reading, 60, 100, false);
        label(labels, "systolic", reading, 90, 140, true);
        label(labels, "diastolic", reading, 60, 90, true);
        label(labels, "spo", reading, 95, null, false);
        label(labels, "temperature", reading, 36.0, 37.5, false);
        label(labels, "glucose", reading, 70, 200, true);
        String sys = labels.get("systolic");
        String dia = labels.get("diastolic");
        if ("Cao".equals(sys) || "Cao".equals(dia)) {
            labels.put("pressure", "Cao");
        } else if ("Thấp".equals(sys) || "Thấp".equals(dia)) {
            labels.put("pressure", "Thấp");
        }
        return labels;
    }

    /** Flags a value below {@code low} ("Thấp") or above {@code high} ("Cao"). */
    private static void label(Map<String, String> labels, String key, Map<String, Object> reading,
                              Number low, Number high, boolean highInclusive) {
        if (!(reading.get(key) instanceof BigDecimal value)) {
            return;
        }
        double v = value.doubleValue();
        if (low != null && v < low.doubleValue()) {
            labels.put(key, "Thấp");
        } else if (high != null && (highInclusive ? v >= high.doubleValue() : v > high.doubleValue())) {
            labels.put(key, "Cao");
        }
    }
}
