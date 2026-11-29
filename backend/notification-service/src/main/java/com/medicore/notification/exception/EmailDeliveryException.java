package com.medicore.notification.exception;

public class EmailDeliveryException extends RuntimeException {
    private final Long notificationId;

    public EmailDeliveryException(Long notificationId) {
        super("Email delivery failed");
        this.notificationId = notificationId;
    }

    public Long getNotificationId() {
        return notificationId;
    }
}
