package com.medicore.payment.service;

import com.medicore.payment.dto.PaymentRequest;
import com.medicore.payment.dto.PaymentVerificationRequest;
import com.medicore.payment.entity.Payment;
import com.medicore.payment.entity.PaymentMethod;
import com.medicore.payment.entity.PaymentStatus;
import com.medicore.payment.exception.PaymentTransitionException;
import com.medicore.payment.gateway.RazorpayGateway;
import com.medicore.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {
    private PaymentRepository repository;
    private RazorpayGateway razorpay;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        repository = mock(PaymentRepository.class);
        razorpay = mock(RazorpayGateway.class);
        service = new PaymentService(repository, razorpay);
        when(repository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsCashOnDeliveryPaymentWithoutCallingRazorpay() {
        var response = service.create(new PaymentRequest(
                41L, new BigDecimal("12.50"), PaymentMethod.COD, "INR"));

        assertEquals(PaymentMethod.COD, response.method());
        assertEquals("INR", response.currency());
        assertEquals(PaymentStatus.PENDING, response.status());
        assertNotNull(response.paymentReference());
        verify(razorpay, never()).createOrder(any(Long.class), anyString(), anyString());
    }

    @Test
    void createsRazorpayOrderForUpiPayment() {
        when(razorpay.createOrder(eq(1250L), eq("INR"), anyString()))
                .thenReturn(new RazorpayGateway.RazorpayOrder("order_test_1"));
        when(razorpay.keyId()).thenReturn("rzp_test_id");

        var response = service.create(new PaymentRequest(
                41L, new BigDecimal("12.50"), PaymentMethod.UPI, "INR"));

        assertEquals(PaymentStatus.PENDING, response.status());
        assertEquals("order_test_1", response.paymentReference());
        assertEquals("rzp_test_id", response.razorpayKeyId());
    }

    @Test
    void verifiesAndCapturesRazorpayPayment() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.UPI, "INR");
        payment.setPaymentReference("order_test_1");
        when(repository.findById(9L)).thenReturn(Optional.of(payment));
        when(razorpay.verifyPaymentSignature("order_test_1", "pay_test_1", "valid-signature"))
                .thenReturn(true);
        when(razorpay.fetchPayment("pay_test_1")).thenReturn(new RazorpayGateway.RazorpayPayment(
                "pay_test_1", "order_test_1", 1250L, "INR", "authorized", null));
        when(razorpay.capturePayment("pay_test_1", 1250L, "INR"))
                .thenReturn(new RazorpayGateway.RazorpayPayment(
                        "pay_test_1", "order_test_1", 1250L, "INR", "captured", null));
        when(razorpay.keyId()).thenReturn("rzp_test_id");

        var response = service.verify(9L, new PaymentVerificationRequest(
                "order_test_1", "pay_test_1", "valid-signature"));

        assertEquals(PaymentStatus.CAPTURED, response.status());
        assertEquals("pay_test_1", response.transactionId());
        assertNotNull(response.paidAt());
    }

    @Test
    void rejectsInvalidSignatureWithoutFetchingProviderPayment() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.UPI, "INR");
        payment.setPaymentReference("order_test_1");
        when(repository.findById(9L)).thenReturn(Optional.of(payment));
        when(razorpay.verifyPaymentSignature("order_test_1", "pay_test_1", "bad-signature"))
                .thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> service.verify(9L,
                new PaymentVerificationRequest("order_test_1", "pay_test_1", "bad-signature")));

        verify(razorpay, never()).fetchPayment(anyString());
    }

    @Test
    void refreshesPendingRazorpayRefundToRefunded() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.UPI, "INR");
        payment.setPaymentReference("order_test_1");
        payment.setTransactionId("pay_test_1");
        payment.transitionTo(PaymentStatus.AUTHORIZED);
        payment.transitionTo(PaymentStatus.CAPTURED);
        when(repository.findById(9L)).thenReturn(Optional.of(payment));
        when(razorpay.createRefund(eq("pay_test_1"), eq(1250L), anyString()))
                .thenReturn(new RazorpayGateway.RazorpayRefund("rfnd_test_1", "pending"));
        when(razorpay.fetchRefund("pay_test_1", "rfnd_test_1"))
                .thenReturn(new RazorpayGateway.RazorpayRefund("rfnd_test_1", "processed"));
        when(razorpay.keyId()).thenReturn("rzp_test_id");

        var pending = service.refund(9L, null);
        var refunded = service.refreshRefund(9L);

        assertEquals(PaymentStatus.REFUND_PENDING, pending.status());
        assertEquals(PaymentStatus.REFUNDED, refunded.status());
        assertEquals(new BigDecimal("12.50"), refunded.refundAmount());
    }

    @Test
    void rejectsSkippingPaymentLifecycleStates() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.COD, "INR");
        when(repository.findById(9L)).thenReturn(Optional.of(payment));

        assertThrows(PaymentTransitionException.class,
                () -> service.status(9L, PaymentStatus.CAPTURED, null, null, null));
    }

    @Test
    void allowsPendingPaymentToFail() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.COD, "INR");
        when(repository.findById(9L)).thenReturn(Optional.of(payment));

        var response = service.status(9L, PaymentStatus.FAILED, null, "Customer cancelled", null);

        assertEquals(PaymentStatus.FAILED, response.status());
        assertEquals("Customer cancelled", response.failureReason());
    }

    @Test
    void preventsRefundedPaymentFromReturningToCaptured() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.COD, "INR");
        payment.transitionTo(PaymentStatus.AUTHORIZED);
        payment.transitionTo(PaymentStatus.CAPTURED);
        payment.setRefundAmount(new BigDecimal("12.50"));
        payment.transitionTo(PaymentStatus.REFUND_PENDING);
        payment.transitionTo(PaymentStatus.REFUNDED);

        assertThrows(PaymentTransitionException.class, () -> payment.transitionTo(PaymentStatus.CAPTURED));
    }

    @Test
    void preventsFailedPaymentFromBeingRefunded() {
        Payment payment = new Payment(41L, new BigDecimal("12.50"), PaymentMethod.COD, "INR");
        payment.transitionTo(PaymentStatus.FAILED);

        assertThrows(PaymentTransitionException.class, () -> payment.transitionTo(PaymentStatus.REFUNDED));
    }
}
