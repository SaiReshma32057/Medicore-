package com.medicore.payment.gateway;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RazorpayClientTest {
    @Test
    void verifiesRazorpayCheckoutSignature() throws Exception {
        String secret = "dummy-test-secret";
        String orderId = "order_test_1";
        String paymentId = "pay_test_1";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(
                mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8)));
        RazorpayClient client = new RazorpayClient("rzp_test_dummy", secret, "https://example.invalid/v1");

        assertTrue(client.verifyPaymentSignature(orderId, paymentId, signature));
        assertFalse(client.verifyPaymentSignature(orderId, paymentId, signature + "00"));
    }
}
