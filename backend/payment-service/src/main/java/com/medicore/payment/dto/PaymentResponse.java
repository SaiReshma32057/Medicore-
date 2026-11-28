package com.medicore.payment.dto;

import com.medicore.payment.entity.PaymentMethod;
import com.medicore.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long orderId,
        BigDecimal amount,
        PaymentMethod method,
        String currency,
        PaymentStatus status,
        String paymentReference,
        String transactionId,
        Instant paidAt,
        String failureReason,
        BigDecimal refundAmount,
        String refundReference,
        Instant createdAt,
        Instant updatedAt,
        String razorpayKeyId) {
}
