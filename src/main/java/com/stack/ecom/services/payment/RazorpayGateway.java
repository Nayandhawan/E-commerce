package com.stack.ecom.services.payment;

import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

@Component
public class RazorpayGateway implements PaymentGateway {

    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;

    public RazorpayGateway(@Value("${razorpay.key.id}") String keyId,
                           @Value("${razorpay.key.secret}") String keySecret,
                           @Value("${razorpay.webhook.secret:}") String webhookSecret) {
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
    }

    @Override
    public String createOrder(long amountInPaise, String receipt) {
        try {
            JSONObject options = new JSONObject();
            options.put("amount", amountInPaise);
            options.put("currency", "INR");
            options.put("receipt", receipt);
            return new RazorpayClient(keyId, keySecret).orders.create(options).get("id");
        } catch (RazorpayException e) {
            throw new IllegalStateException("Could not create payment order", e);
        }
    }

    @Override
    public boolean isSignatureValid(String gatewayOrderId, String paymentId, String signature) {
        if (gatewayOrderId == null || paymentId == null) return false;
        return isSignedWith(keySecret, (gatewayOrderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8), signature);
    }

    @Override
    public boolean isWebhookValid(byte[] body, String signature) {
        return isSignedWith(webhookSecret, body, signature);
    }

    @Override
    public Optional<String> findCapturedPayment(String gatewayOrderId) {
        try {
            return new RazorpayClient(keyId, keySecret).orders.fetchPayments(gatewayOrderId).stream()
                    .filter(payment -> "captured".equals(payment.get("status")))
                    .map(payment -> payment.<String>get("id"))
                    .findFirst();
        } catch (RazorpayException e) {
            throw new IllegalStateException("Could not look up payments: " + e.getMessage(), e);
        }
    }

    @Override
    public String refundInFull(String paymentId) {
        try {
            RazorpayClient client = new RazorpayClient(keyId, keySecret);
            if ("full".equals(client.payments.fetch(paymentId).toJson().optString("refund_status"))) return "already-refunded";
            // No amount means the whole payment
            return client.payments.refund(paymentId, new JSONObject().put("speed", "normal")).get("id");
        } catch (RazorpayException e) {
            throw new IllegalStateException("Razorpay refused the refund: " + e.getMessage(), e);
        }
    }

    /** An unset secret rejects everything. */
    private static boolean isSignedWith(String secret, byte[] message, String signature) {
        if (secret.isBlank() || signature == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = HexFormat.of().formatHex(mac.doFinal(message)).getBytes(StandardCharsets.UTF_8);
            return MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", e);
        }
    }

    @Override
    public String publicKey() {
        return keyId;
    }
}
