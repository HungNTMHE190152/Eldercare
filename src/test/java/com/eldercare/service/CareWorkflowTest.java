package com.eldercare.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class CareWorkflowTest {
    @Test void shiftBoundaries() {
        assertEquals("Morning", CareService.shiftAt(LocalTime.of(7, 0)));
        assertEquals("Morning", CareService.shiftAt(LocalTime.of(11, 59)));
        assertEquals("Afternoon", CareService.shiftAt(LocalTime.of(13, 30)));
        assertEquals("Afternoon", CareService.shiftAt(LocalTime.of(17, 29)));
        assertEquals("Night", CareService.shiftAt(LocalTime.of(19, 0)));
        assertEquals("Night", CareService.shiftAt(LocalTime.of(22, 59)));
    }

    @Test void breaksAreNotShifts() {
        for (String time : new String[]{"06:59", "12:00", "13:29", "17:30", "18:59", "23:00", "00:00"}) {
            assertThrows(IllegalArgumentException.class, () -> CareService.shiftAt(LocalTime.parse(time)), time);
        }
    }

    @Test void initialDeadlineAndMakeUp() {
        LocalDate day = LocalDate.of(2026, 12, 14);
        assertFalse(ExamService.outsideInitialWindow(day, day, day.plusDays(1)));
        assertTrue(ExamService.outsideInitialWindow(day, day.plusDays(1), day.plusDays(2)));
        assertFalse(ExamService.outsideInitialWindow(day, day.plusDays(2), day.plusDays(2)));
    }

    @Test void reportUsesMinutePrecisionAndRejectsImpossibleTimes() {
        LocalDateTime time = LocalDateTime.of(2025, 1, 1, 8, 5);
        Map<String, Object> task = Map.of("startedAt", time.plusSeconds(58), "scheduled", time.minusHours(1));
        assertDoesNotThrow(() -> CareService.validatePerformedTime(task, time));
        assertThrows(IllegalArgumentException.class, () -> CareService.validatePerformedTime(task, time.minusMinutes(1)));
        assertThrows(IllegalArgumentException.class, () -> CareService.validatePerformedTime(task, LocalDateTime.MAX));
        assertThrows(IllegalArgumentException.class, () ->
                CareService.validatePerformedTime(Map.of("scheduled", time), time.minusMinutes(1)));
    }
}
