package com.medicore.payment.dto;

import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record RefundRequest(@Positive BigDecimal amount) {
}
