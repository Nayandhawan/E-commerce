package com.stack.ecom.checkout;

import com.stack.ecom.entity.Product;
import com.stack.ecom.entity.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Each test is an attack that worked before the checkout was fixed. */
class AccessAndBypassTest extends ShopTestSupport {

    @Test
    void orderCannotBePlacedWithoutPaying() throws Exception {
        User user = newCustomer();
        addToCart(user, newProduct(500, 5));
        as(user, json(post("/api/customer/cart/place-order"), "{\"userId\":" + user.getId() + ",\"address\":\"x\"}"));
        assertThat(placedOrdersOf(user).size()).isZero();
    }

    @Test
    void customerCannotPlaceAnotherCustomersOrder() throws Exception {
        User victim = newCustomer();
        addToCart(victim, newProduct(500, 5));
        as(newCustomer(), json(post("/api/customer/cart/place-order"), "{\"userId\":" + victim.getId() + ",\"address\":\"x\"}"));
        assertThat(placedOrdersOf(victim).size()).isZero();
    }

    @Test
    void decreasingQuantityCannotMakeTheTotalNegative() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        addToCart(user, product);
        for (int i = 0; i < 3; i++) {
            as(user, json(put("/api/customer/cart/decrease"), "{\"productId\":" + product.getId() + "}"));
        }
        assertThat(cartOf(user).getAmount()).isZero();
    }

    @Test
    void customerCannotReadAnotherCustomersNotificationsOrWishlist() throws Exception {
        Long victim = newCustomer().getId();
        User attacker = newCustomer();
        as(attacker, get("/api/customer/notifications/" + victim)).andExpect(status().isForbidden());
        as(attacker, get("/api/customer/wishlist/" + victim)).andExpect(status().isForbidden());
    }

    @Test
    void customerCannotReadAnotherCustomersOrderItems() throws Exception {
        User victim = newCustomer();
        addToCart(victim, newProduct(500, 5));
        as(newCustomer(), get("/api/customer/cart/order/" + cartOf(victim).getId())).andExpect(status().isNotFound());
    }

    @Test
    void customerCannotUseAdminEndpoints() throws Exception {
        as(newCustomer(), get("/api/admin/orders")).andExpect(status().isForbidden());
    }
}
