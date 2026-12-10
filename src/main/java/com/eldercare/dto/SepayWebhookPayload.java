package com.eldercare.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.Objects;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SepayWebhookPayload(
        long id,
        String gateway,
        String transactionDate,
        String accountNumber,
        String subAccount,
        String code,
        String content,
        String transferType,
        String description,
        BigDecimal transferAmount,
        BigDecimal accumulated,
        String referenceCode,
        String referenceNumber
) {
    public boolean isIncoming() {
        return "in".equalsIgnoreCase(Objects.toString(transferType, "").strip());
    }

    public String effectiveReference() {
        if (referenceCode != null && !referenceCode.isBlank()) {
            return referenceCode.strip();
        }
        if (referenceNumber != null && !referenceNumber.isBlank()) {
            return referenceNumber.strip();
        }
        return "";
    }
}
