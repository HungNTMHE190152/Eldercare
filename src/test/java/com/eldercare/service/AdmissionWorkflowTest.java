package com.eldercare.service;

import com.eldercare.constants.Constants;
import com.eldercare.controller.AdmissionServlet;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AdmissionWorkflowTest {
    @Test
    void mapsAllAdmissionStatusesToStagesAndNextActorLabels() {
        assertEquals(1, AdmissionService.workflowStage("PENDING"));
        assertEquals(1, AdmissionService.workflowStage("NEEDS_DOCUMENTS"));
        assertEquals(2, AdmissionService.workflowStage("UNDER_REVIEW"));
        assertEquals(2, AdmissionService.workflowStage("REJECTED"));
        assertEquals(3, AdmissionService.workflowStage("APPROVED"));
        assertEquals(4, AdmissionService.workflowStage("ROOM_SELECTED"));
        assertEquals(4, AdmissionService.workflowStage("WAITING_CONTRACT_APPROVAL"));
        assertEquals(4, AdmissionService.workflowStage("CONTRACT_CHANGES"));
        assertEquals(5, AdmissionService.workflowStage("WAITING_CONFIRMATION"));
        assertEquals(5, AdmissionService.workflowStage("CONFIRMED"));
        assertEquals(6, AdmissionService.workflowStage("ADMITTED"));
        assertEquals(0, AdmissionService.workflowStage("CANCELLED"));
        assertEquals(0, AdmissionService.workflowStage(null));

        for (String status : Constants.ADMISSION_STATUS_LABELS.keySet()) {
            String label = AdmissionService.nextActorLabel(status);
            assertNotNull(label, "Missing nextActorLabel for " + status);
            assertFalse(label.isBlank(), "Blank nextActorLabel for " + status);
            assertNotEquals(status, label, "Fallback label used for known status " + status);
        }

        assertEquals(List.of(1, 2, 3, 4, 5, 6), List.of(
                AdmissionService.workflowStage("PENDING"),
                AdmissionService.workflowStage("UNDER_REVIEW"),
                AdmissionService.workflowStage("APPROVED"),
                AdmissionService.workflowStage("ROOM_SELECTED"),
                AdmissionService.workflowStage("CONFIRMED"),
                AdmissionService.workflowStage("ADMITTED")
        ));
    }

    @Test
    void buildsCompactPageNumbersWithEllipsis() {
        assertEquals(List.of(1), AdmissionServlet.buildPageNumbers(1, 1));
        assertEquals(List.of(1, 2, 3, 4, 5), AdmissionServlet.buildPageNumbers(3, 5));
        assertEquals(List.of(1, 2, 3, 4, 0, 12), AdmissionServlet.buildPageNumbers(1, 12));
        assertEquals(List.of(1, 0, 5, 6, 7, 0, 12), AdmissionServlet.buildPageNumbers(6, 12));
        assertEquals(List.of(1, 0, 9, 10, 11, 12), AdmissionServlet.buildPageNumbers(12, 12));
    }

    @Test
    void calculatesTenPercentVatRoundedToWholeVnd() {
        assertEquals(0, AdmissionPaymentService.vatAmount(java.math.BigDecimal.ZERO).intValue());
        assertEquals(1_400_000, AdmissionPaymentService.vatAmount(java.math.BigDecimal.valueOf(14_000_000)).intValue());
        assertEquals(1_520_000, AdmissionPaymentService.vatAmount(java.math.BigDecimal.valueOf(15_200_000)).intValue());
        assertEquals(16_720_000, AdmissionPaymentService.totalWithVat(
                java.math.BigDecimal.valueOf(14_000_000), java.math.BigDecimal.valueOf(1_200_000)).intValue());
        assertEquals(500_001, AdmissionPaymentService.vatAmount(java.math.BigDecimal.valueOf(5_000_005)).intValue());
    }
}
