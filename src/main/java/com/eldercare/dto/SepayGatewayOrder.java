package com.eldercare.dto;

import java.math.BigDecimal;

public record SepayGatewayOrder(
        String id,
        String orderId,
        String orderInvoiceNumber,
        String orderStatus,
        BigDecimal orderAmount,
        String orderCurrency,
        String orderDescription,
        String paymentMethod,
        String transactionId,
        String transactionStatus,
        BigDecimal transactionAmount
) {
    public boolean isCaptured() {
        return "CAPTURED".equalsIgnoreCase(orderStatus) || "PAID".equalsIgnoreCase(orderStatus);
    }

    public BigDecimal effectiveAmount() {
        if (transactionAmount != null && transactionAmount.signum() > 0) {
            return transactionAmount;
        }
        return orderAmount == null ? BigDecimal.ZERO : orderAmount;
    }

    public String effectiveTxKey() {
        if (orderId != null && !orderId.isBlank()) {
            return orderId.strip();
        }
        if (transactionId != null && !transactionId.isBlank()) {
            return transactionId.strip();
        }
        if (id != null && !id.isBlank()) {
            return id.strip();
        }
        return orderInvoiceNumber == null ? "" : orderInvoiceNumber.strip();
    }
}
