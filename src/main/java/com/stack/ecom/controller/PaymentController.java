package com.stack.ecom.controller;

import com.stack.ecom.dto.PaymentOrderDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stack.ecom.dto.DeliveryDto;
import com.stack.ecom.services.checkout.CheckoutService;
import com.stack.ecom.services.checkout.PaymentConfirmation;
import com.stack.ecom.services.payment.PaymentGateway;
import jakarta.validation.Valid;
import java.io.IOException;
import com.stack.ecom.utils.SecurityUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payment")
public class PaymentController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PaymentController.class);

    private final CheckoutService checkoutService;
    private final PaymentConfirmation confirmation;
    private final PaymentGateway gateway;
    private final ObjectMapper json;
    private final SecurityUtils securityUtils;

    public PaymentController(CheckoutService checkoutService, PaymentConfirmation confirmation, PaymentGateway gateway,
                             ObjectMapper json, SecurityUtils securityUtils) {
        this.checkoutService = checkoutService;
        this.confirmation = confirmation;
        this.gateway = gateway;
        this.json = json;
        this.securityUtils = securityUtils;
    }

    /** The amount comes from the caller's stored cart, never from the request. */
    @PostMapping("/create-order")
    public ResponseEntity<PaymentOrderDto> createOrder(@Valid @RequestBody DeliveryDto delivery) {
        return ResponseEntity.ok(checkoutService.startPayment(securityUtils.getCurrentUserId(), delivery));
    }

    /**
     * Razorpay calls this when money is captured, so an order is placed even if the customer
     * closes the browser right after paying. The signature covers the raw bytes of the body.
     */
    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(@RequestBody byte[] body,
                                        @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) throws IOException {
        if (!gateway.isWebhookValid(body, signature)) {
            log.warn("Rejected a webhook call. If Razorpay sent it, RAZORPAY_WEBHOOK_SECRET doesn't match the dashboard.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        JsonNode event = json.readTree(body);
        if ("payment.captured".equals(event.path("event").asText())) {
            JsonNode payment = event.at("/payload/payment/entity");
            confirmation.fromGateway(payment.path("order_id").asText(), payment.path("id").asText());
        }
        return ResponseEntity.ok().build();
    }
}
