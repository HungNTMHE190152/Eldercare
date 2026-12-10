package com.eldercare.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * One medicine line written by the doctor (Circular 26/2025/TT-BYT): name, strength, route, amount per dose,
 * dose times in the day, period and extra instructions. A chronic disease allows a period up to 90 days instead of 30.
 */
public record PrescriptionDraft(String name, String strength, String route, BigDecimal dose, String unit,
                                List<LocalTime> times, LocalDate starts, LocalDate ends, String instructions,
                                boolean chronic) {}
