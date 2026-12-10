package com.eldercare.dto;

import java.math.BigDecimal;

public record SepaySyncResult(
        Outcome outcome,
        Integer invoiceId,
        Integer requestId,
        String paymentCode,
        BigDecimal amount,
        BigDecimal balance,
        boolean paid,
        String message
) {
    public enum Outcome {
        RECORDED,
        PARTIAL,
        OVERPAID,
        ALREADY_PROCESSED,
        ALREADY_PAID,
        IGNORED_OUT,
        ACCOUNT_MISMATCH,
        INVALID_AMOUNT,
        UNMATCHED
    }

    public boolean applied() {
        return outcome == Outcome.RECORDED || outcome == Outcome.PARTIAL || outcome == Outcome.OVERPAID;
    }
}
