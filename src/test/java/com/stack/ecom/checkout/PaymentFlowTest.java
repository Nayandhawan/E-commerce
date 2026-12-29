package com.stack.ecom.checkout;

import com.jayway.jsonpath.JsonPath;
import com.stack.ecom.entity.Coupon;
import com.stack.ecom.entity.Product;
import com.stack.ecom.entity.ProductVariant;
import com.stack.ecom.repository.CouponRepository;
import com.stack.ecom.repository.ProductVariantRepository;
import com.stack.ecom.services.checkout.PaymentRecovery;
import com.stack.ecom.services.checkout.RefundService;
import org.springframework.beans.factory.annotation.Autowired;
import com.stack.ecom.entity.User;
import com.stack.ecom.services.payment.RazorpayGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Only the network call to Razorpay is faked. Signatures are really computed and checked. */
class PaymentFlowTest extends ShopTestSupport {

    private static final String RUN = UUID.randomUUID().toString();

    @SpyBean RazorpayGateway gateway;
    @Autowired RefundService refunds;
    @Autowired PaymentRecovery recovery;
    @Autowired CouponRepository coupons;
    @Autowired ProductVariantRepository variants;

    @BeforeEach
    void fakeRazorpayNetworkCall() {
        doAnswer(call -> "order_" + UUID.randomUUID()).when(gateway).createOrder(anyLong(), anyString());
        doReturn("rfnd_test").when(gateway).refundInFull(anyString());
    }

    private String startPayment(User user, String body) throws Exception {
        String response = as(user, json(post("/api/payment/create-order"), body)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.razorpayOrderId");
    }

    private static String sign(String orderId, String paymentId) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-razorpay-secret".getBytes(), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal((orderId + "|" + paymentId).getBytes()));
    }

    private ResultActions placeOrder(User user, String orderId, String paymentId, String signature) throws Exception {
        return as(user, json(post("/api/customer/cart/place-order"), """
                {"razorpayOrderId":"%s","razorpayPaymentId":"%s","razorpaySignature":"%s"}
                """.formatted(orderId, paymentId, signature)));
    }

    private static List<Integer> together(Callable<Integer> a, Callable<Integer> b) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> results = pool.invokeAll(List.of(a, b));
            return List.of(results.get(0).get(), results.get(1).get());
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void paidCartBecomesAnOrderAndStockFalls() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        String orderId = startPayment(user, DELIVERY);

        placeOrder(user, orderId, "pay_ok_" + RUN, sign(orderId, "pay_ok_" + RUN)).andExpect(status().isCreated());

        assertThat(placedOrdersOf(user).size()).isEqualTo(1);
        assertThat(stockOf(product)).isEqualTo(4);
        assertThat(cartOf(user).getAmount()).isZero();
    }

    @Test
    void messagesNameTheProductInsteadOfTheOrderNumber() throws Exception {
        User user = newCustomer();
        Product first = newProduct(500, 5);
        addToCart(user, first);
        addToCart(user, newProduct(300, 5));
        String orderId = startPayment(user, DELIVERY);
        placeOrder(user, orderId, "pay_named_" + RUN, sign(orderId, "pay_named_" + RUN)).andExpect(status().isCreated());
        cancel(user).andExpect(status().isOk());

        String items = first.getName() + " and 1 more item";
        as(user, get("/api/customer/notifications/" + user.getId()))
                .andExpect(jsonPath("$[*].message").value(org.hamcrest.Matchers.hasItems(
                        "Order placed: " + items, "Order cancelled: " + items)));
        verify(emailService).sendOrderConfirmation(eq(user.getEmail()), anyString(), any(), eq(items));
    }

    @Test
    void priceSentByTheBrowserIsIgnored() throws Exception {
        User user = newCustomer();
        addToCart(user, newProduct(500, 5));
        startPayment(user, DELIVERY.replaceFirst("\\{", "{\"amount\":1,"));
        verify(gateway).createOrder(eq(50_000L), anyString());
    }

    @Test
    void forgedSignatureIsRejected() throws Exception {
        User user = newCustomer();
        addToCart(user, newProduct(500, 5));
        String orderId = startPayment(user, DELIVERY);
        placeOrder(user, orderId, "pay_x_" + RUN, "forged").andExpect(status().isBadRequest());
        assertThat(placedOrdersOf(user).size()).isZero();
    }

    @Test
    void anotherCustomersPaymentCannotBeUsed() throws Exception {
        User payer = newCustomer();
        addToCart(payer, newProduct(500, 5));
        String orderId = startPayment(payer, DELIVERY);
        User thief = newCustomer();
        addToCart(thief, newProduct(9000, 5));
        placeOrder(thief, orderId, "pay_y_" + RUN, sign(orderId, "pay_y_" + RUN)).andExpect(status().isBadRequest());
        assertThat(placedOrdersOf(thief).size()).isZero();
    }

    @Test
    void itemsAddedAfterPayingAreNotGivenAway() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        String orderId = startPayment(user, DELIVERY);
        as(user, json(put("/api/customer/cart/increase"), "{\"productId\":" + product.getId() + "}")).andExpect(status().isOk());
        placeOrder(user, orderId, "pay_z_" + RUN, sign(orderId, "pay_z_" + RUN)).andExpect(status().isBadRequest());
        assertThat(stockOf(product)).isEqualTo(5);
    }

    @Test
    void doubleClickPlacesOneOrder() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        String orderId = startPayment(user, DELIVERY);
        Callable<Integer> click = () -> placeOrder(user, orderId, "pay_twice_" + RUN, sign(orderId, "pay_twice_" + RUN)).andReturn().getResponse().getStatus();
        assertThat(together(click, click)).containsExactly(201, 201);
        assertThat(placedOrdersOf(user).size()).isEqualTo(1);
        assertThat(stockOf(product)).isEqualTo(4);
    }

    @Test
    void twoBuyersCannotBothGetTheLastItem() throws Exception {
        Product last = newProduct(500, 1);
        User a = newCustomer(), b = newCustomer();
        addToCart(a, last);
        addToCart(b, last);
        String orderA = startPayment(a, DELIVERY), orderB = startPayment(b, DELIVERY);
        assertThat(together(
                () -> placeOrder(a, orderA, "pay_a_" + RUN, sign(orderA, "pay_a_" + RUN)).andReturn().getResponse().getStatus(),
                () -> placeOrder(b, orderB, "pay_b_" + RUN, sign(orderB, "pay_b_" + RUN)).andReturn().getResponse().getStatus()))
                .containsExactlyInAnyOrder(201, 400);
        assertThat(stockOf(last)).isZero();
    }

    private static String signWebhook(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-webhook-secret".getBytes(), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes()));
    }

    private ResultActions webhook(String orderId, String paymentId) throws Exception {
        String body = """
                {"event":"payment.captured","payload":{"payment":{"entity":{"id":"%s","order_id":"%s"}}}}""".formatted(paymentId, orderId);
        return mvc.perform(json(post("/api/payment/webhook"), body).header("X-Razorpay-Signature", signWebhook(body)));
    }

    private String paidOrder(User user) throws Exception {
        String orderId = startPayment(user, DELIVERY), paymentId = "pay_" + UUID.randomUUID();
        placeOrder(user, orderId, paymentId, sign(orderId, paymentId)).andExpect(status().isCreated());
        return paymentId;
    }

    @Test
    void webhookPlacesTheOrderWhenTheBrowserNeverComesBack() throws Exception {
        User user = newCustomer();
        addToCart(user, newProduct(500, 5));
        String orderId = startPayment(user, DELIVERY), paymentId = "pay_" + UUID.randomUUID();

        webhook(orderId, paymentId).andExpect(status().isOk());
        webhook(orderId, paymentId).andExpect(status().isOk());
        placeOrder(user, orderId, paymentId, sign(orderId, paymentId)).andExpect(status().isCreated());

        assertThat(placedOrdersOf(user).size()).isEqualTo(1);
        assertThat(placedOrdersOf(user).get(0).getAddress()).isEqualTo("1 Test Street, Pune, MH - 411001, India");
    }

    @Test
    void paymentNobodyReportedIsFoundAndPlaced() throws Exception {
        User paid = newCustomer(), abandoned = newCustomer();
        addToCart(paid, newProduct(500, 5));
        addToCart(abandoned, newProduct(500, 5));
        String paidOrder = startPayment(paid, DELIVERY);
        startPayment(abandoned, DELIVERY);
        doReturn(Optional.empty()).when(gateway).findCapturedPayment(anyString());
        doReturn(Optional.of("pay_" + UUID.randomUUID())).when(gateway).findCapturedPayment(paidOrder);

        recovery.recoverRecent();
        assertThat(placedOrdersOf(paid).size()).as("too soon, the customer may still be paying").isZero();

        recovery.recover(Instant.now().minusSeconds(3600), Instant.now().plusSeconds(1));
        assertThat(placedOrdersOf(paid).size()).isEqualTo(1);
        assertThat(placedOrdersOf(abandoned).size()).isZero();
    }

    @Test
    void forgedWebhookIsRejected() throws Exception {
        User user = newCustomer();
        addToCart(user, newProduct(500, 5));
        String body = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_f\",\"order_id\":\"" + startPayment(user, DELIVERY) + "\"}}}}";
        mvc.perform(json(post("/api/payment/webhook"), body).header("X-Razorpay-Signature", "forged")).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/payment/webhook"), body)).andExpect(status().isUnauthorized());
        assertThat(placedOrdersOf(user).size()).isZero();
    }

    @Test
    void webhookForAnotherSystemsPaymentIsIgnoredAndNotRefunded() throws Exception {
        webhook("order_not_ours", "pay_not_ours").andExpect(status().isOk());
        verify(gateway, never()).refundInFull("pay_not_ours");
    }

    @Test
    void paidButSoldOutIsRefunded() throws Exception {
        Product product = newProduct(500, 1);
        User user = newCustomer();
        addToCart(user, product);
        String orderId = startPayment(user, DELIVERY), paymentId = "pay_" + UUID.randomUUID();
        product.setStockQuantity(0L);
        products.save(product);

        placeOrder(user, orderId, paymentId, sign(orderId, paymentId)).andExpect(status().isBadRequest());
        placeOrder(user, orderId, paymentId, sign(orderId, paymentId)).andExpect(status().isBadRequest());

        verify(gateway, timeout(5000).times(1)).refundInFull(paymentId);
        assertThat(placedOrdersOf(user).size()).isZero();
    }

    @Test
    void productDeletedWhilePayingIsRefundedNotLost() throws Exception {
        User user = newCustomer();
        Product kept = newProduct(500, 5), deleted = newProduct(300, 5);
        addToCart(user, kept);
        addToCart(user, deleted);
        String orderId = startPayment(user, DELIVERY), paymentId = "pay_" + UUID.randomUUID();
        asAdmin(delete("/api/admin/products/" + deleted.getId())).andExpect(status().isNoContent());

        placeOrder(user, orderId, paymentId, sign(orderId, paymentId)).andExpect(status().isBadRequest());

        verify(gateway, timeout(5000)).refundInFull(paymentId);
        as(user, get("/api/customer/cart/" + user.getId())).andExpect(jsonPath("$.amount").value(500));
    }

    @Test
    void failedRefundIsRetried() throws Exception {
        User user = newCustomer();
        addToCart(user, newProduct(500, 5));
        String paymentId = paidOrder(user);
        doThrow(new IllegalStateException("Razorpay is down")).doReturn("rfnd_late").when(gateway).refundInFull(paymentId);
        cancel(user).andExpect(status().isOk());
        verify(gateway, timeout(5000)).refundInFull(paymentId);

        refunds.retryPending();
        refunds.retryPending();

        verify(gateway, times(2)).refundInFull(paymentId);
    }

    private ResultActions cancel(User user) throws Exception {
        return as(user, patch("/api/customer/cart/order/" + placedOrdersOf(user).get(0).getId() + "/cancel").param("userId", user.getId().toString()));
    }

    @Test
    void cancellingRefundsAndRestocksOnce() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        String paymentId = paidOrder(user);
        assertThat(stockOf(product)).isEqualTo(4);
        Long id = placedOrdersOf(user).get(0).getId();
        Callable<Integer> click = () -> as(user, patch("/api/customer/cart/order/" + id + "/cancel").param("userId", user.getId().toString()))
                .andReturn().getResponse().getStatus();

        assertThat(together(click, click)).containsExactlyInAnyOrder(200, 400);

        assertThat(stockOf(product)).isEqualTo(5);
        verify(gateway, timeout(5000).times(1)).refundInFull(paymentId);
    }

    @Test
    void orderMovesOnlyForwardAndReturnRefunds() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        String paymentId = paidOrder(user);
        Long id = placedOrdersOf(user).get(0).getId();
        String order = "/api/admin/orders/" + id;

        as(user, multipart("/api/customer/reviews").param("productId", product.getId().toString()).param("rating", "5")).andExpect(status().isBadRequest());
        asAdmin(patch(order + "/Delivered")).andExpect(status().isBadRequest());
        asAdmin(patch(order + "/Shipped")).andExpect(status().isOk());
        as(user, patch("/api/customer/cart/order/" + id + "/cancel").param("userId", user.getId().toString())).andExpect(status().isBadRequest());
        asAdmin(patch(order + "/Delivered")).andExpect(status().isOk());
        as(user, multipart("/api/customer/reviews").param("productId", product.getId().toString()).param("rating", "5")).andExpect(status().isCreated());
        as(user, multipart("/api/customer/reviews").param("productId", product.getId().toString()).param("rating", "1")).andExpect(status().isBadRequest());
        as(user, patch("/api/customer/cart/order/" + id + "/return").param("userId", user.getId().toString()).param("reason", "Broken")).andExpect(status().isOk());
        asAdmin(patch(order + "/return").param("action", "approve")).andExpect(status().isOk());

        verify(gateway, timeout(5000).times(1)).refundInFull(paymentId);
        assertThat(stockOf(product)).isEqualTo(5);
        asAdmin(delete("/api/admin/products/" + product.getId())).andExpect(status().isBadRequest());
    }

    @Test
    void changedPriceIsShownBeforePaying() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        product.setPrice(700L);
        products.save(product);
        as(user, json(post("/api/payment/create-order"), DELIVERY)).andExpect(status().isBadRequest());
        assertThat(cartOf(user).getAmount()).isEqualTo(700);
        startPayment(user, DELIVERY);
        verify(gateway).createOrder(eq(70_000L), anyString());
    }

    @Test
    void couponIsDroppedWhenTheCartFallsBelowItsMinimum() throws Exception {
        Coupon coupon = new Coupon();
        coupon.setCode("MIN" + UUID.randomUUID());
        coupon.setDiscount(10L);
        coupon.setMinOrderAmount(1000L);
        coupons.save(coupon);
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        String line = "{\"productId\":" + product.getId() + "}";
        as(user, json(put("/api/customer/cart/increase"), line)).andExpect(status().isOk());
        as(user, post("/api/customer/cart/" + user.getId() + "/coupon").param("code", coupon.getCode())).andExpect(status().isOk());
        assertThat(cartOf(user).getAmount()).isEqualTo(900);
        as(user, json(put("/api/customer/cart/decrease"), line)).andExpect(status().isOk());
        assertThat(cartOf(user).getAmount()).isEqualTo(500);
    }

    @Test
    void chosenVariantIsRequiredAndItsOwnStockIsUsed() throws Exception {
        Product product = newProduct(500, 100);
        ProductVariant large = new ProductVariant();
        large.setProduct(product);
        large.setSize("L");
        large.setStockQuantity(1L);
        variants.save(large);
        User user = newCustomer();
        as(user, json(post("/api/customer/cart"), "{\"productId\":" + product.getId() + "}")).andExpect(status().isBadRequest());
        as(user, json(post("/api/customer/cart"), "{\"productId\":" + product.getId() + ",\"variantId\":" + large.getId() + "}")).andExpect(status().isCreated());
        paidOrder(user);
        assertThat(variants.findById(large.getId()).orElseThrow().getStockQuantity()).isZero();
        assertThat(stockOf(product)).isEqualTo(100);
    }
}
