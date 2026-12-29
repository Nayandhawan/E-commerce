package com.stack.ecom.checkout;

import com.stack.ecom.entity.CartItems;
import com.stack.ecom.entity.Product;
import com.stack.ecom.entity.ProductVariant;
import com.stack.ecom.entity.Review;
import com.stack.ecom.entity.User;
import com.stack.ecom.repository.ProductVariantRepository;
import com.stack.ecom.repository.ReviewRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GuestShoppingTest extends ShopTestSupport {

    @Autowired ProductVariantRepository variants;
    @Autowired ReviewRepository reviews;

    private ResultActions merge(User user, String items) throws Exception {
        return as(user, json(post("/api/customer/cart/merge"), items));
    }

    private static String line(Product product, Long variant, long quantity) {
        return "[{\"productId\":%d,\"variantId\":%s,\"quantity\":%d}]".formatted(product.getId(), variant, quantity);
    }

    private long quantityOf(User user) throws Exception {
        CartItems item = cartItems.findAll().stream().filter(i -> i.getUser().getId().equals(user.getId())).findFirst().orElseThrow();
        return item.getQuantity();
    }

    @Test
    void visitorsCanBrowseButNotOpenAccountPages() throws Exception {
        long id = newProduct(500, 5).getId();
        for (String page : new String[]{"", "/search?name=Product", "/" + id, "/" + id + "/related?category=x", "/" + id + "/images"}) {
            mvc.perform(get("/api/customer/products" + page)).andExpect(status().isOk());
        }
        for (String page : new String[]{"products/" + id + "/notify/1", "cart/1", "wishlist/1", "cart/1/orders", "addresses/1", "profile/1"}) {
            mvc.perform(get("/api/customer/" + page)).andExpect(status().isUnauthorized());
        }
        mvc.perform(json(post("/api/customer/cart/merge"), "[]")).andExpect(status().isUnauthorized());
    }

    @Test
    void signingInMovesTheCartAtTheShopsPrice() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        merge(user, line(product, null, 3).replace("}]", ",\"price\":1}]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        assertThat(cartOf(user).getAmount()).isEqualTo(1500);
    }

    @Test
    void mergingTwiceDoesNotDoubleTheCart() throws Exception {
        User user = newCustomer();
        Product product = newProduct(500, 5);
        merge(user, line(product, null, 2));
        merge(user, line(product, null, 2));
        assertThat(quantityOf(user)).isEqualTo(2);
        merge(user, line(product, null, -4));
        assertThat(quantityOf(user)).isEqualTo(2);
    }

    @Test
    void problemItemsAreReportedAndTheRestIsKept() throws Exception {
        User user = newCustomer();
        Product scarce = newProduct(500, 2);
        Product soldOut = newProduct(300, 0);
        String items = "[{\"productId\":999999,\"quantity\":1},{\"productId\":%d,\"quantity\":1},{\"productId\":%d,\"quantity\":9}]"
                .formatted(soldOut.getId(), scarce.getId());
        merge(user, items).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[2]", containsString("Only 2")));
        assertThat(cartOf(user).getAmount()).isEqualTo(1000);
    }

    @Test
    void theChosenOptionIsKept() throws Exception {
        User user = newCustomer();
        Product shirt = newProduct(500, 0);
        ProductVariant medium = new ProductVariant();
        medium.setProduct(shirt);
        medium.setSize("M");
        medium.setStockQuantity(4L);
        medium = variants.save(medium);
        merge(user, line(shirt, null, 1)).andExpect(jsonPath("$[0]", containsString("choose an option")));
        merge(user, line(shirt, medium.getId(), 2)).andExpect(jsonPath("$", empty()));
        assertThat(quantityOf(user)).isEqualTo(2);
    }

    @Test
    void publicReviewsHideTheFullNameAndAccount() throws Exception {
        User user = newCustomer();
        user.setName("Asha Rao");
        users.save(user);
        Product product = newProduct(500, 5);
        Review review = new Review();
        review.setUser(user);
        review.setProduct(product);
        review.setRating(5L);
        review.setDescription("Good");
        reviews.save(review);
        mvc.perform(get("/api/customer/products/" + product.getId()))
                .andExpect(jsonPath("$.reviewDtoList[0].username").value("Asha R."))
                .andExpect(jsonPath("$.reviewDtoList[0].userId", nullValue()));
    }
}
