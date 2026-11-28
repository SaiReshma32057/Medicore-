package com.medicore.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record PaymentVerificationRequest(
        @NotBlank @JsonProperty("razorpay_order_id") String orderId,
        @NotBlank @JsonProperty("razorpay_payment_id") String paymentId,
        @NotBlank @JsonProperty("razorpay_signature") String signature) {
}
