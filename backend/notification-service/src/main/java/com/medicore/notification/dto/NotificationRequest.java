package com.medicore.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record NotificationRequest(
        @NotNull Long userId,
        @NotBlank String message,
        @NotBlank @Email String recipientEmail,
        @NotBlank String subject) {
}
