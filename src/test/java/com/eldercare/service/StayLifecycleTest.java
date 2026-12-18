package com.eldercare.service;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class StayLifecycleTest {
    private final LocalDate start=LocalDate.of(2026,12,1);

    @Test void refusesExpiredUpgradesEvenAtBoundary() {
        var end=start.plusMonths(1);
        for (var day: List.of(end,end.plusDays(1))) {
            assertThrows(IllegalStateException.class,() -> AdmissionService.computeUpgradeQuote(
                    BigDecimal.valueOf(8000000),BigDecimal.valueOf(14000000),start,end,day));
        }
    }

    @Test void calendarTermsNeverAddAnExtraInvoice() {
        for (var date : List.of(start, LocalDate.of(2027,1,31), LocalDate.of(2028,1,31),
                LocalDate.of(2028,2,29), LocalDate.of(2027,2,1), LocalDate.of(2027,4,1))) {
            for (int months : List.of(1,2,3,6,12)) {
                var end = AdmissionService.computeEndDate(date,months);
                var dates = StayLifecycle.cycles(date,end,end,null);
                assertEquals(months - 1, dates.size());
                for (int i=1; i<months; i++) assertEquals(date.plusMonths(i),dates.get(i-1));
                assertTrue(StayLifecycle.cycles(date,end,date.plusMonths(1).minusDays(1),null).isEmpty());
            }
        }
    }

    @Test void usesOriginalDayAndOnlyBillsUncoveredExtensionDays() {
        var jan = LocalDate.of(2028,1,31);
        var feb = jan.plusMonths(1);
        var mar = jan.plusMonths(2);
        var month = StayLifecycle.monthAt(jan,feb);
        assertEquals(31,month.days());
        assertEquals(mar,month.end());
        assertEquals(29,StayLifecycle.monthAt(jan,feb.minusDays(1)).days());
        assertEquals(BigDecimal.valueOf(500000), month.prorate(BigDecimal.valueOf(3100000),5));
        assertEquals(List.of(feb.plusDays(2)), StayLifecycle.cycles(jan,feb.plusDays(7),mar,feb.plusDays(2)));
        assertTrue(StayLifecycle.cycles(jan,mar,mar,mar).isEmpty());
    }

    @Test void alreadyIssuedLegacyMonthDoesNotGenerateASecondCharge() {
        var covered = StayLifecycle.coverage(start,start,start.plusDays(30),start.plusDays(60));
        assertEquals(start.plusMonths(2),covered);
        assertTrue(StayLifecycle.cycles(start,start.plusMonths(2),start.plusMonths(2),covered).isEmpty());
    }

    @Test void holdExpiresAtExactDeadline() {
        var limit=start.atStartOfDay().plusHours(72);
        assertTrue(StayLifecycle.elapsed(java.sql.Timestamp.valueOf(limit),limit));
        assertFalse(StayLifecycle.elapsed(limit,limit.minusSeconds(1)));
    }

    @Test void creditsExcludePreviousRefundsAndAppliedAmounts() {
        var received=BigDecimal.valueOf(140);
        var returned=BigDecimal.valueOf(20);
        var total=BigDecimal.valueOf(100);
        assertEquals(BigDecimal.valueOf(20),StayLedger.refundable(received,returned,total,false));
        assertEquals(BigDecimal.valueOf(120),StayLedger.refundable(received,returned,total,true));
        assertEquals(BigDecimal.ZERO,StayLedger.refundable(returned,returned,total,true));
    }
}
