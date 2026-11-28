package com.medicore.payment.gateway;

public interface RazorpayGateway {
    String keyId();

    RazorpayOrder createOrder(long amount, String currency, String receipt);

    RazorpayPayment fetchPayment(String paymentId);

    RazorpayPayment capturePayment(String paymentId, long amount, String currency);

    RazorpayRefund createRefund(String paymentId, long amount, String receipt);

    RazorpayRefund fetchRefund(String paymentId, String refundId);

    boolean verifyPaymentSignature(String orderId, String paymentId, String signature);

    record RazorpayOrder(String id) {
    }

    record RazorpayPayment(
            String id,
            String orderId,
            long amount,
            String currency,
            String status,
            String errorDescription) {
    }

    record RazorpayRefund(String id, String status) {
    }
}
