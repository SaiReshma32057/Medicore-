package com.medicore.payment.dto;

import com.medicore.payment.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.Locale;

public record PaymentRequest(
        @NotNull @Positive Long orderId,
        @NotNull @Positive BigDecimal amount,
        @NotNull PaymentMethod method,
        @Pattern(regexp = "^[A-Z]{3}$") String currency) {

    public PaymentRequest {
        currency = currency == null || currency.isBlank()
                ? "INR"
                : currency.toUpperCase(Locale.ROOT);
    }
}
