package com.medicore.delivery.service;

import com.medicore.delivery.dto.*;
import com.medicore.delivery.entity.Delivery;
import com.medicore.delivery.exception.DeliveryNotFoundException;
import com.medicore.delivery.repository.DeliveryRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class DeliveryService {
  private static final Set<String> STATUSES = Set.of("CREATED", "IN_TRANSIT", "DELIVERED", "FAILED");
  private static final Map<String, Set<String>> ALLOWED_TRANSITIONS =
      Map.of(
          "CREATED", Set.of("IN_TRANSIT", "FAILED"),
          "IN_TRANSIT", Set.of("DELIVERED", "FAILED"),
          "DELIVERED", Set.of(),
          "FAILED", Set.of());

  private final DeliveryRepository repository;

  public DeliveryService(DeliveryRepository repository) {
    this.repository = repository;
  }

  public DeliveryResponse create(DeliveryRequest r) {
    return response(repository.save(new Delivery(r.orderId(), r.address())));
  }

  public List<DeliveryResponse> findAll() {
    return repository.findAll().stream().map(this::response).toList();
  }

  public DeliveryResponse find(Long id) {
    return response(
        repository
            .findById(id)
            .orElseThrow(() -> new DeliveryNotFoundException("Delivery not found")));
  }

  public DeliveryResponse status(Long id, String s) {
    if (s == null || !STATUSES.contains(s))
      throw new IllegalArgumentException("Invalid status");
    Delivery d =
        repository
            .findById(id)
            .orElseThrow(() -> new DeliveryNotFoundException("Delivery not found"));
    if (s.equals(d.getStatus())) {
      return response(d);
    }
    Set<String> allowedStatuses = ALLOWED_TRANSITIONS.get(d.getStatus());
    if (allowedStatuses == null || !allowedStatuses.contains(s)) {
      throw new IllegalArgumentException(
          "Invalid status transition: " + d.getStatus() + " -> " + s);
    }
    d.setStatus(s);
    return response(repository.save(d));
  }

  private DeliveryResponse response(Delivery d) {
    return new DeliveryResponse(d.getId(), d.getOrderId(), d.getAddress(), d.getStatus());
  }
}
