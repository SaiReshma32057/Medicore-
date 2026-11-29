package com.medicore.notification.service;

import com.medicore.notification.dto.NotificationRequest;
import com.medicore.notification.dto.NotificationResponse;
import com.medicore.notification.entity.Notification;
import com.medicore.notification.exception.EmailDeliveryException;
import com.medicore.notification.repository.NotificationRepository;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    private final JavaMailSender mailSender;
    private final String senderAddress;

    public NotificationService(
            NotificationRepository repository,
            JavaMailSender mailSender,
            @Value("${SMTP_FROM:no-reply@localhost}") String senderAddress) {
        this.repository = repository;
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
    }

    public NotificationResponse create(NotificationRequest request) {
        Notification notification = repository.save(new Notification(
                request.userId(),
                request.message(),
                request.recipientEmail(),
                request.subject()));

        try {
            SimpleMailMessage email = new SimpleMailMessage();
            email.setFrom(senderAddress);
            email.setTo(notification.getRecipientEmail());
            email.setSubject(notification.getSubject());
            email.setText(notification.getMessage());
            mailSender.send(email);
        } catch (MailException exception) {
            notification.setStatus("FAILED");
            notification = repository.save(notification);
            throw new EmailDeliveryException(notification.getId());
        }

        notification.setEmailDelivered(true);
        notification.setStatus("SENT");
        return response(repository.save(notification));
    }

    public NotificationResponse find(Long id) {
        return response(repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found")));
    }

    public NotificationResponse status(Long id, String status) {
        if (!Set.of("PENDING", "SENT", "FAILED").contains(status)) {
            throw new IllegalArgumentException("Invalid status");
        }
        Notification notification = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if ("SENT".equals(status) && !notification.isEmailDelivered()) {
            throw new IllegalArgumentException("Email delivery has not succeeded");
        }
        notification.setStatus(status);
        return response(repository.save(notification));
    }

    private NotificationResponse response(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getUserId(),
                notification.getMessage(),
                notification.getRecipientEmail(),
                notification.getSubject(),
                notification.getStatus());
    }
}
