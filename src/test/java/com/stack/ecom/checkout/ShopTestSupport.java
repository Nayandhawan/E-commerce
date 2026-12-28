package com.stack.ecom.checkout;

import com.stack.ecom.entity.*;
import com.stack.ecom.enums.OrderStatus;
import com.stack.ecom.enums.UserRole;
import com.stack.ecom.repository.*;
import com.stack.ecom.services.email.EmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.List;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ShopTestSupport {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;
    @Autowired CartItemsRepository cartItems;
    @MockBean EmailService emailService;

    User newCustomer() {
        User user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setName("Customer");
        user.setPassword("unused");
        user.setRole(UserRole.CUSTOMER);
        return users.save(user);
    }

    Product newProduct(long price, long stock) {
        Category category = new Category();
        category.setName("Category " + UUID.randomUUID());
        category.setDescription("test");
        Product product = new Product();
        product.setName("Product");
        product.setPrice(price);
        product.setStockQuantity(stock);
        product.setCategory(categories.save(category));
        return products.save(product);
    }

    ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(SecurityMockMvcRequestPostProcessors.user(user.getEmail()).roles("CUSTOMER")));
    }

    static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    Order cartOf(User user) {
        return orders.findFirstByUserIdAndOrderStatus(user.getId(), OrderStatus.PENDING);
    }

    List<Order> placedOrdersOf(User user) {
        return orders.findByUserIdAndOrderStatusIn(user.getId(), List.of(OrderStatus.PLACED));
    }

    static final String DELIVERY = """
            {"street":"1 Test Street","city":"Pune","state":"MH","zipCode":"411001","country":"India"}""";

    void addToCart(User user, Product product) throws Exception {
        as(user, json(MockMvcRequestBuilders.post("/api/customer/cart"), "{\"productId\":" + product.getId() + "}"))
                .andExpect(MockMvcResultMatchers.status().isCreated());
    }

    ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(SecurityMockMvcRequestPostProcessors.user("admin@test.com").roles("ADMIN")));
    }

    long stockOf(Product product) {
        return products.findById(product.getId()).orElseThrow().getStockQuantity();
    }
}
