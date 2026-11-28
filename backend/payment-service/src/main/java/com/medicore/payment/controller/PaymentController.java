package com.medicore.payment.controller;

import com.medicore.payment.dto.PaymentRequest;
import com.medicore.payment.dto.PaymentResponse;
import com.medicore.payment.dto.PaymentVerificationRequest;
import com.medicore.payment.dto.RefundRequest;
import com.medicore.payment.entity.PaymentStatus;
import com.medicore.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse create(@Valid @RequestBody PaymentRequest request) {
        return service.create(request);
    }

    @GetMapping("/{id}")
    public PaymentResponse find(@PathVariable Long id) {
        return service.find(id);
    }

    @PatchMapping("/{id}/status")
    public PaymentResponse status(
            @PathVariable Long id,
            @RequestParam PaymentStatus value,
            @RequestParam(required = false) String transactionId,
            @RequestParam(required = false) String failureReason,
            @RequestParam(required = false) BigDecimal refundAmount) {
        return service.status(id, value, transactionId, failureReason, refundAmount);
    }

    @PostMapping("/{id}/verify")
    public PaymentResponse verify(
            @PathVariable Long id,
            @Valid @RequestBody PaymentVerificationRequest request) {
        return service.verify(id, request);
    }

    @PostMapping("/{id}/refund")
    public PaymentResponse refund(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) RefundRequest request) {
        return service.refund(id, request == null ? null : request.amount());
    }

    @PostMapping("/{id}/refund/refresh")
    public PaymentResponse refreshRefund(@PathVariable Long id) {
        return service.refreshRefund(id);
    }
}
