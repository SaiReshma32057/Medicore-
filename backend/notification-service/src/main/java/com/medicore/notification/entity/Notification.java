package com.medicore.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String message;

    @Column(length = 320)
    private String recipientEmail;

    private String subject;

    @Column(name = "email_delivered")
    private Boolean emailDelivered = false;

    @Column(nullable = false)
    private String status = "PENDING";

    protected Notification() {
    }

    public Notification(Long userId, String message, String recipientEmail, String subject) {
        this.userId = userId;
        this.message = message;
        this.recipientEmail = recipientEmail;
        this.subject = subject;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getMessage() {
        return message;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public String getSubject() {
        return subject;
    }

    public boolean isEmailDelivered() {
        return Boolean.TRUE.equals(emailDelivered);
    }

    public String getStatus() {
        return status;
    }

    public void setEmailDelivered(boolean emailDelivered) {
        this.emailDelivered = emailDelivered;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
