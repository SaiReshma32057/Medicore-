package com.medicore.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.medicore.notification.dto.NotificationRequest;
import com.medicore.notification.entity.Notification;
import com.medicore.notification.exception.EmailDeliveryException;
import com.medicore.notification.repository.NotificationRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

class NotificationServiceTest {
    private final NotificationRepository repository = org.mockito.Mockito.mock(NotificationRepository.class);
    private final JavaMailSender mailSender = org.mockito.Mockito.mock(JavaMailSender.class);
    private final NotificationService service =
            new NotificationService(repository, mailSender, "notifications@example.test");
    private final List<String> savedStatuses = new ArrayList<>();

    @BeforeEach
    void setUp() {
        savedStatuses.clear();
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            savedStatuses.add(notification.getStatus());
            if (notification.getId() == null) {
                ReflectionTestUtils.setField(notification, "id", 42L);
            }
            return notification;
        });
    }

    @Test
    void sendsEmailAndPersistsSentStatus() {
        var response = service.create(validRequest());

        assertEquals("SENT", response.status());
        assertEquals(List.of("PENDING", "SENT"), savedStatuses);
        ArgumentCaptor<SimpleMailMessage> emailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(emailCaptor.capture());
        assertEquals("notifications@example.test", emailCaptor.getValue().getFrom());
        assertEquals("patient@example.test", emailCaptor.getValue().getTo()[0]);
        assertEquals("Appointment reminder", emailCaptor.getValue().getSubject());
        assertEquals("Your appointment is tomorrow.", emailCaptor.getValue().getText());
    }

    @Test
    void persistsFailedStatusAndThrowsSafeDeliveryError() {
        doThrow(new MailSendException("provider error with sensitive details"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> service.create(validRequest()));

        assertEquals(42L, exception.getNotificationId());
        assertEquals("Email delivery failed", exception.getMessage());
        assertEquals(List.of("PENDING", "FAILED"), savedStatuses);
    }

    @Test
    void cannotManuallyMarkUndeliveredNotificationAsSent() {
        Notification notification = new Notification(
                7L, "A message", "patient@example.test", "A subject");
        when(repository.findById(42L)).thenReturn(Optional.of(notification));

        assertThrows(IllegalArgumentException.class, () -> service.status(42L, "SENT"));
    }

    @Test
    void requestRequiresValidEmailAndNonBlankSubject() {
        NotificationRequest invalidRequest = new NotificationRequest(
                7L, "A message", "not-an-email", " ");

        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();
            var violations = validator.validate(invalidRequest);

            assertEquals(2, violations.size());
        }
    }

    private NotificationRequest validRequest() {
        return new NotificationRequest(
                7L,
                "Your appointment is tomorrow.",
                "patient@example.test",
                "Appointment reminder");
    }
}
