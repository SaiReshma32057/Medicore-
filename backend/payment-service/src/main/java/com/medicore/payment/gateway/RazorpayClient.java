package com.medicore.payment.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.medicore.payment.exception.PaymentProviderConfigurationException;
import com.medicore.payment.exception.PaymentProviderException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

@Component
public class RazorpayClient implements RazorpayGateway {
    private final String keyId;
    private final String keySecret;
    private final RestClient restClient;

    public RazorpayClient(
            @Value("${razorpay.key-id:}") String keyId,
            @Value("${razorpay.key-secret:}") String keySecret,
            @Value("${razorpay.base-url:https://api.razorpay.com/v1}") String baseUrl) {
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> {
                    if (!keyId.isBlank() && !keySecret.isBlank()) {
                        headers.setBasicAuth(keyId, keySecret, StandardCharsets.UTF_8);
                    }
                    headers.setContentType(MediaType.APPLICATION_JSON);
                })
                .build();
    }

    @Override
    public String keyId() {
        requireConfiguration();
        return keyId;
    }

    @Override
    public RazorpayOrder createOrder(long amount, String currency, String receipt) {
        requireConfiguration();
        OrderResponse response = restClient.post()
                .uri("/orders")
                .body(Map.of("amount", amount, "currency", currency, "receipt", receipt))
                .retrieve()
                .body(OrderResponse.class);
        if (response == null || response.id() == null || response.id().isBlank()) {
            throw new PaymentProviderException("Razorpay returned an incomplete order response");
        }
        return new RazorpayOrder(response.id());
    }

    @Override
    public RazorpayPayment fetchPayment(String paymentId) {
        requireConfiguration();
        return payment(restClient.get()
                .uri("/payments/{paymentId}", paymentId)
                .retrieve()
                .body(PaymentResponse.class));
    }

    @Override
    public RazorpayPayment capturePayment(String paymentId, long amount, String currency) {
        requireConfiguration();
        return payment(restClient.post()
                .uri("/payments/{paymentId}/capture", paymentId)
                .body(Map.of("amount", amount, "currency", currency))
                .retrieve()
                .body(PaymentResponse.class));
    }

    @Override
    public RazorpayRefund createRefund(String paymentId, long amount, String receipt) {
        requireConfiguration();
        RefundResponse response = restClient.post()
                .uri("/payments/{paymentId}/refund", paymentId)
                .body(Map.of("amount", amount, "notes", Map.of("receipt", receipt)))
                .retrieve()
                .body(RefundResponse.class);
        return refund(response);
    }

    @Override
    public RazorpayRefund fetchRefund(String paymentId, String refundId) {
        requireConfiguration();
        RefundResponse response = restClient.get()
                .uri("/payments/{paymentId}/refunds/{refundId}", paymentId, refundId)
                .retrieve()
                .body(RefundResponse.class);
        return refund(response);
    }

    @Override
    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        requireConfiguration();
        if (signature == null || signature.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
            byte[] actual = HexFormat.of().parseHex(signature);
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException e) {
            return false;
        } catch (java.security.GeneralSecurityException e) {
            throw new PaymentProviderException("Unable to verify Razorpay payment signature", e);
        }
    }

    private RazorpayPayment payment(PaymentResponse response) {
        if (response == null || response.id() == null || response.status() == null) {
            throw new PaymentProviderException("Razorpay returned an incomplete payment response");
        }
        return new RazorpayPayment(
                response.id(),
                response.orderId(),
                response.amount(),
                response.currency(),
                response.status(),
                response.errorDescription());
    }

    private RazorpayRefund refund(RefundResponse response) {
        if (response == null || response.id() == null || response.status() == null) {
            throw new PaymentProviderException("Razorpay returned an incomplete refund response");
        }
        return new RazorpayRefund(response.id(), response.status());
    }

    private void requireConfiguration() {
        if (keyId.isBlank() || keySecret.isBlank()) {
            throw new PaymentProviderConfigurationException(
                    "Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET to use UPI payments");
        }
    }

    private record OrderResponse(String id) {
    }

    private record PaymentResponse(
            String id,
            @JsonProperty("order_id") String orderId,
            long amount,
            String currency,
            String status,
            @JsonProperty("error_description") String errorDescription) {
    }

    private record RefundResponse(String id, String status) {
    }
}
