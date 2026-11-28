package com.medicore.payment.service;

import com.medicore.payment.dto.PaymentRequest;
import com.medicore.payment.dto.PaymentResponse;
import com.medicore.payment.dto.PaymentVerificationRequest;
import com.medicore.payment.entity.Payment;
import com.medicore.payment.entity.PaymentMethod;
import com.medicore.payment.entity.PaymentStatus;
import com.medicore.payment.exception.PaymentProviderConfigurationException;
import com.medicore.payment.exception.PaymentProviderException;
import com.medicore.payment.exception.PaymentTransitionException;
import com.medicore.payment.gateway.RazorpayGateway;
import com.medicore.payment.gateway.RazorpayGateway.RazorpayOrder;
import com.medicore.payment.gateway.RazorpayGateway.RazorpayPayment;
import com.medicore.payment.gateway.RazorpayGateway.RazorpayRefund;
import com.medicore.payment.repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;

@Service
public class PaymentService {
    private final PaymentRepository repository;
    private final RazorpayGateway razorpay;

    public PaymentService(PaymentRepository repository, RazorpayGateway razorpay) {
        this.repository = repository;
        this.razorpay = razorpay;
    }

    public PaymentResponse create(PaymentRequest request) {
        long amountInSubunits = amountInSubunits(request.amount(), request.currency());
        Payment payment = new Payment(
                request.orderId(),
                request.amount(),
                request.method(),
                request.currency());
        payment.setPaymentReference("PAY-" + UUID.randomUUID());
        payment = repository.save(payment);

        if (payment.getMethod() == PaymentMethod.COD) {
            return response(payment, null);
        }

        try {
            RazorpayOrder order = razorpay.createOrder(
                    amountInSubunits,
                    payment.getCurrency(),
                    payment.getPaymentReference());
            payment.setPaymentReference(order.id());
            payment = repository.save(payment);
            return response(payment, razorpay.keyId());
        } catch (PaymentProviderConfigurationException | PaymentProviderException | RestClientException e) {
            payment.setFailureReason("Razorpay order creation failed");
            payment.transitionTo(PaymentStatus.FAILED);
            repository.save(payment);
            throw e;
        }
    }

    public PaymentResponse find(Long id) {
        return response(findPayment(id), null);
    }

    public PaymentResponse status(
            Long id,
            PaymentStatus nextStatus,
            String transactionId,
            String failureReason,
            BigDecimal refundAmount) {
        Payment payment = findPayment(id);
        if (payment.getMethod() != PaymentMethod.COD) {
            throw new IllegalArgumentException("Manual status updates are only available for cash-on-delivery payments");
        }

        if (nextStatus == PaymentStatus.FAILED && (failureReason == null || failureReason.isBlank())) {
            throw new IllegalArgumentException("failureReason is required when failing a payment");
        }
        if (nextStatus == PaymentStatus.REFUND_PENDING) {
            validateRefundAmount(payment, refundAmount);
            payment.setRefundAmount(refundAmount);
        }
        if (nextStatus == PaymentStatus.REFUNDED && payment.getRefundAmount() == null) {
            throw new IllegalArgumentException("Set refundAmount before marking a refund complete");
        }
        if (transactionId != null && !transactionId.isBlank()) {
            payment.setTransactionId(transactionId);
        }
        if (failureReason != null && !failureReason.isBlank()) {
            payment.setFailureReason(failureReason);
        }
        payment.transitionTo(nextStatus);
        return response(repository.save(payment), null);
    }

    public PaymentResponse verify(Long id, PaymentVerificationRequest request) {
        Payment payment = findPayment(id);
        if (payment.getMethod() != PaymentMethod.UPI) {
            throw new IllegalArgumentException("Razorpay verification is only available for UPI payments");
        }
        if (!payment.getPaymentReference().equals(request.orderId())) {
            throw new IllegalArgumentException("Razorpay order does not match this payment");
        }
        if (!razorpay.verifyPaymentSignature(request.orderId(), request.paymentId(), request.signature())) {
            throw new IllegalArgumentException("Invalid Razorpay payment signature");
        }
        if (payment.getStatus() == PaymentStatus.CAPTURED
                && request.paymentId().equals(payment.getTransactionId())) {
            return response(payment, razorpay.keyId());
        }
        if (payment.getStatus() != PaymentStatus.PENDING && payment.getStatus() != PaymentStatus.AUTHORIZED) {
            throw new PaymentTransitionException("Payment cannot be verified in status " + payment.getStatus());
        }

        RazorpayPayment providerPayment = razorpay.fetchPayment(request.paymentId());
        validateProviderPayment(payment, request, providerPayment);
        if ("failed".equals(providerPayment.status())) {
            if (payment.getStatus() == PaymentStatus.PENDING) {
                payment.setFailureReason(limitFailureReason(providerPayment.errorDescription()));
                payment.transitionTo(PaymentStatus.FAILED);
                return response(repository.save(payment), null);
            }
            throw new PaymentTransitionException("An authorized payment cannot be marked failed");
        }
        if (!"authorized".equals(providerPayment.status()) && !"captured".equals(providerPayment.status())) {
            throw new PaymentProviderException("Razorpay payment is not authorized or captured");
        }

        if (payment.getStatus() == PaymentStatus.PENDING) {
            payment.setTransactionId(request.paymentId());
            payment.transitionTo(PaymentStatus.AUTHORIZED);
            payment = repository.save(payment);
        }

        RazorpayPayment captured = providerPayment;
        if ("authorized".equals(providerPayment.status())) {
            captured = razorpay.capturePayment(
                    request.paymentId(),
                    amountInSubunits(payment.getAmount(), payment.getCurrency()),
                    payment.getCurrency());
        }
        validateProviderPayment(payment, request, captured);
        if (!"captured".equals(captured.status())) {
            throw new PaymentProviderException("Razorpay did not confirm payment capture");
        }
        payment.transitionTo(PaymentStatus.CAPTURED);
        return response(repository.save(payment), razorpay.keyId());
    }

    public PaymentResponse refund(Long id, BigDecimal requestedAmount) {
        Payment payment = findPayment(id);
        if (payment.getMethod() != PaymentMethod.UPI) {
            throw new IllegalArgumentException("Use the COD status endpoint to record an offline refund");
        }
        if (payment.getStatus() == PaymentStatus.REFUND_PENDING && payment.getRefundReference() != null) {
            return refreshRefund(payment);
        }
        if (payment.getStatus() == PaymentStatus.REFUND_PENDING) {
            throw new PaymentTransitionException(
                    "Refund initiation outcome is unknown; reconcile with Razorpay before retrying");
        }
        if (payment.getStatus() != PaymentStatus.CAPTURED) {
            throw new PaymentTransitionException("Only captured payments can be refunded");
        }

        BigDecimal amount = requestedAmount == null ? payment.getAmount() : requestedAmount;
        validateRefundAmount(payment, amount);
        long amountInSubunits = amountInSubunits(amount, payment.getCurrency());
        payment.setRefundAmount(amount);
        payment.transitionTo(PaymentStatus.REFUND_PENDING);
        payment = repository.save(payment);

        RazorpayRefund refund = razorpay.createRefund(
                payment.getTransactionId(),
                amountInSubunits,
                "REF-" + payment.getId() + "-" + UUID.randomUUID());
        payment.setRefundReference(refund.id());
        applyRefundStatus(payment, refund.status());
        return response(repository.save(payment), razorpay.keyId());
    }

    public PaymentResponse refreshRefund(Long id) {
        return refreshRefund(findPayment(id));
    }

    private PaymentResponse refreshRefund(Payment payment) {
        if (payment.getStatus() != PaymentStatus.REFUND_PENDING
                || payment.getRefundReference() == null
                || payment.getRefundReference().isBlank()) {
            throw new PaymentTransitionException("There is no Razorpay refund to refresh");
        }
        RazorpayRefund refund = razorpay.fetchRefund(payment.getTransactionId(), payment.getRefundReference());
        applyRefundStatus(payment, refund.status());
        return response(repository.save(payment), razorpay.keyId());
    }

    private void applyRefundStatus(Payment payment, String providerStatus) {
        if ("processed".equals(providerStatus)) {
            payment.transitionTo(PaymentStatus.REFUNDED);
            payment.setFailureReason(null);
        } else if ("failed".equals(providerStatus)) {
            payment.setFailureReason("Razorpay refund failed; manual reconciliation is required");
        } else if (!"pending".equals(providerStatus)) {
            throw new PaymentProviderException("Razorpay returned an unknown refund status");
        }
    }

    private void validateProviderPayment(
            Payment payment,
            PaymentVerificationRequest request,
            RazorpayPayment providerPayment) {
        if (!request.paymentId().equals(providerPayment.id())
                || !request.orderId().equals(providerPayment.orderId())
                || !payment.getCurrency().equals(providerPayment.currency())
                || amountInSubunits(payment.getAmount(), payment.getCurrency()) != providerPayment.amount()) {
            throw new IllegalArgumentException("Razorpay payment details do not match the stored payment");
        }
    }

    private long amountInSubunits(BigDecimal amount, String currencyCode) {
        Currency currency;
        try {
            currency = Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid ISO 4217 currency code");
        }
        int fractionDigits = currency.getDefaultFractionDigits();
        if (fractionDigits < 0) {
            throw new IllegalArgumentException("Unsupported currency");
        }
        try {
            return amount.movePointRight(fractionDigits).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Amount has too many decimal places for " + currencyCode);
        }
    }

    private void validateRefundAmount(Payment payment, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException("Refund amount must be positive and no greater than the payment amount");
        }
        amountInSubunits(amount, payment.getCurrency());
    }

    private Payment findPayment(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
    }

    private String limitFailureReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return "Razorpay payment failed";
        }
        return reason.length() <= 512 ? reason : reason.substring(0, 512);
    }

    private PaymentResponse response(Payment payment, String razorpayKeyId) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getMethod(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getPaymentReference(),
                payment.getTransactionId(),
                payment.getPaidAt(),
                payment.getFailureReason(),
                payment.getRefundAmount(),
                payment.getRefundReference(),
                payment.getCreatedAt(),
                payment.getUpdatedAt(),
                razorpayKeyId);
    }
}
