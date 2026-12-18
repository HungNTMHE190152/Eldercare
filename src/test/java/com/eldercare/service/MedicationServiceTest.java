package com.eldercare.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MedicationServiceTest {
    private static Map<String, Object> prescriptionRow(int exam, int id, String status) {
        var row = new LinkedHashMap<String, Object>();
        row.put("exam", exam);
        row.put("id", id);
        row.put("status", status);
        row.put("resident", 10);
        row.put("elderly", "Nguyễn Văn An");
        row.put("doctor", "BS. Trần Minh Đức");
        row.put("examined", Date.valueOf(LocalDate.of(2026, 12, 10)));
        row.put("findings", "Tăng huyết áp");
        row.put("question", null);
        row.put("answer", null);
        row.put("name", "Thuốc " + id);
        row.put("strength", "5mg");
        row.put("route", "ORAL");
        row.put("dosage", new BigDecimal("1"));
        row.put("unit", "viên");
        row.put("times", "08:00, 20:00");
        row.put("starts", "2026-12-10");
        row.put("ends", "2026-12-20");
        return row;
    }

    @Test
    void ordersAggregateStatusUsesHighestActivePriority() {
        var stoppedPlusActive = MedicationService.orders(List.of(
                prescriptionRow(1, 101, "STOPPED"),
                prescriptionRow(1, 102, "ACTIVE")));
        assertEquals(1, stoppedPlusActive.size());
        assertEquals("ACTIVE", stoppedPlusActive.getFirst().get("status"));

        var completedPlusActive = MedicationService.orders(List.of(
                prescriptionRow(2, 103, "COMPLETED"),
                prescriptionRow(2, 104, "ACTIVE")));
        assertEquals("ACTIVE", completedPlusActive.getFirst().get("status"));

        var activePlusConfirmed = MedicationService.orders(List.of(
                prescriptionRow(3, 105, "ACTIVE"),
                prescriptionRow(3, 106, "CONFIRMED")));
        assertEquals("CONFIRMED", activePlusConfirmed.getFirst().get("status"));

        var expiredPlusStopped = MedicationService.orders(List.of(
                prescriptionRow(4, 107, "STOPPED"),
                prescriptionRow(4, 108, "EXPIRED")));
        assertEquals("EXPIRED", expiredPlusStopped.getFirst().get("status"));
    }

    @Test
    void hitNotTakenStreakDetectsFreshStreaksAndAvoidsDuplicateAlerts() {
        assertTrue(MedicationService.hitNotTakenStreak(List.of("REFUSED", "REFUSED", "REFUSED"), 1));
        assertTrue(MedicationService.hitNotTakenStreak(List.of("MISSED", "MISSED", "MISSED"), 1));
        assertTrue(MedicationService.hitNotTakenStreak(List.of("MISSED", "REFUSED", "MISSED", "GIVEN"), 1));

        // 4th consecutive single outcome: prior 3 were already not taken -> do not notify again
        assertFalse(MedicationService.hitNotTakenStreak(List.of("REFUSED", "REFUSED", "REFUSED", "REFUSED"), 1));

        // Batch sweep of 4 overdue doses after a GIVEN dose -> fresh streak
        assertTrue(MedicationService.hitNotTakenStreak(List.of("MISSED", "MISSED", "MISSED", "MISSED", "GIVEN"), 4));

        // Batch sweep of 1 overdue dose when the prior 3 were already MISSED -> already notified
        assertFalse(MedicationService.hitNotTakenStreak(List.of("MISSED", "MISSED", "MISSED", "MISSED", "GIVEN"), 1));

        assertFalse(MedicationService.hitNotTakenStreak(List.of("REFUSED", "MISSED"), 1));
    }

    @Test
    void slotsReturnsOnlyRemainingFutureDoseTimes() {
        var times = List.of(LocalTime.of(8, 0), LocalTime.of(20, 0));

        // Expired course
        assertTrue(MedicationService.slots(times, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10),
                LocalDateTime.of(2026, 12, 11, 9, 0)).isEmpty());

        // Final day after 20:00
        assertTrue(MedicationService.slots(times, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 17),
                LocalDateTime.of(2026, 12, 17, 20, 30)).isEmpty());

        // Mid-course late delivery: misses 08:00 on Dec 17, gets 20:00 on Dec 17 and both doses on Dec 18
        var remaining = MedicationService.slots(times, LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 18),
                LocalDateTime.of(2026, 12, 17, 10, 0));
        assertEquals(List.of(
                LocalDateTime.of(2026, 12, 17, 20, 0),
                LocalDateTime.of(2026, 12, 18, 8, 0),
                LocalDateTime.of(2026, 12, 18, 20, 0)), remaining);
    }
}
