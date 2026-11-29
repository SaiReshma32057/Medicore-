package com.medicore.notification.dto;

public record NotificationResponse(
        Long id,
        Long userId,
        String message,
        String recipientEmail,
        String subject,
        String status) {
}
