package com.medicore.delivery.service;

import com.medicore.delivery.entity.Delivery;
import com.medicore.delivery.exception.DeliveryNotFoundException;
import com.medicore.delivery.repository.DeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeliveryServiceTest {
  private DeliveryRepository repository;
  private DeliveryService service;

  @BeforeEach
  void setUp() {
    repository = mock(DeliveryRepository.class);
    service = new DeliveryService(repository);
    when(repository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @ParameterizedTest
  @CsvSource({
    "CREATED, IN_TRANSIT",
    "CREATED, FAILED",
    "IN_TRANSIT, DELIVERED",
    "IN_TRANSIT, FAILED"
  })
  void allowsOnlyDefinedTransitions(String currentStatus, String nextStatus) {
    Delivery delivery = deliveryWithStatus(currentStatus);
    when(repository.findById(5L)).thenReturn(Optional.of(delivery));

    var response = service.status(5L, nextStatus);

    assertEquals(nextStatus, response.status());
    assertEquals(nextStatus, delivery.getStatus());
    verify(repository).save(delivery);
  }

  @Test
  void repeatingCurrentStatusReturnsUnchangedDeliveryWithoutSaving() {
    Delivery delivery = deliveryWithStatus("IN_TRANSIT");
    when(repository.findById(5L)).thenReturn(Optional.of(delivery));

    var response = service.status(5L, "IN_TRANSIT");

    assertEquals("IN_TRANSIT", response.status());
    assertEquals("IN_TRANSIT", delivery.getStatus());
    verify(repository, never()).save(any(Delivery.class));
  }

  @ParameterizedTest
  @CsvSource({
    "CREATED, DELIVERED",
    "DELIVERED, FAILED",
    "FAILED, IN_TRANSIT"
  })
  void rejectsInvalidAndTerminalTransitionsWithoutSaving(
      String currentStatus, String nextStatus) {
    Delivery delivery = deliveryWithStatus(currentStatus);
    when(repository.findById(5L)).thenReturn(Optional.of(delivery));

    assertThrows(IllegalArgumentException.class, () -> service.status(5L, nextStatus));

    verify(repository, never()).save(any(Delivery.class));
  }

  @Test
  void rejectsUnknownStatusWithoutSaving() {
    assertThrows(IllegalArgumentException.class, () -> service.status(5L, "OUT_FOR_DELIVERY"));

    verify(repository, never()).save(any(Delivery.class));
  }

  @Test
  void rejectsMissingDeliveryWithoutSaving() {
    when(repository.findById(5L)).thenReturn(Optional.empty());

    assertThrows(DeliveryNotFoundException.class, () -> service.status(5L, "IN_TRANSIT"));

    verify(repository, never()).save(any(Delivery.class));
  }

  private Delivery deliveryWithStatus(String status) {
    Delivery delivery = new Delivery(23L, "42 Example Street");
    delivery.setStatus(status);
    return delivery;
  }
}
