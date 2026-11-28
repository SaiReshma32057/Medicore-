package com.medicore.delivery.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DeliveryRequest(@NotNull @Positive Long orderId, @NotBlank String address) {
}
