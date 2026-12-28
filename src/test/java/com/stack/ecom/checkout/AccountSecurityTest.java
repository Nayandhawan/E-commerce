package com.stack.ecom.checkout;

import com.jayway.jsonpath.JsonPath;
import com.stack.ecom.entity.User;
import com.stack.ecom.utils.OtpStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountSecurityTest extends ShopTestSupport {

    @Autowired OtpStore otps;

    private String signUp() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(json(post("/api/auth/signup"), "{\"name\":\"Asha\",\"email\":\"" + email + "\",\"password\":\"password1\"}")).andExpect(status().isCreated());
        return email;
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(json(post("/api/auth/login"), "{\"username\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .with(r -> { r.setRemoteAddr("10.0.0." + Math.abs(email.hashCode() % 250)); return r; }));
    }

    private String token(String email) throws Exception {
        return JsonPath.read(login(email, "password1").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    private ResultActions profile(String email, String token) throws Exception {
        return mvc.perform(get("/api/customer/profile/" + users.findFirstByEmail(email).orElseThrow().getId()).header("Authorization", "Bearer " + token));
    }

    @Test
    void repeatedWrongPasswordsAreBlocked() throws Exception {
        String email = signUp();
        for (int i = 0; i < 5; i++) login(email, "wrong").andExpect(status().isUnauthorized());
        login(email, "password1").andExpect(status().isTooManyRequests());
    }

    @Test
    void missingOrBrokenTokenGets401() throws Exception {
        mvc.perform(get("/api/customer/products")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/customer/products").header("Authorization", "Bearer nonsense")).andExpect(status().isUnauthorized());
    }

    @Test
    void oldTokenDoesNotFollowAnEmailToItsNewOwner() throws Exception {
        String email = signUp(), token = token(email);
        User first = users.findFirstByEmail(email).orElseThrow();
        first.setEmail(UUID.randomUUID() + "@example.com");
        users.save(first);
        mvc.perform(json(post("/api/auth/signup"), "{\"name\":\"New owner\",\"email\":\"" + email + "\",\"password\":\"password1\"}")).andExpect(status().isCreated());
        profile(email, token).andExpect(status().isForbidden());
    }

    @Test
    void passwordResetSignsOutOldSessions() throws Exception {
        String email = signUp(), token = token(email);
        profile(email, token).andExpect(status().isOk());
        Thread.sleep(1100); // token times are whole seconds
        String body = "{\"email\":\"" + email + "\",\"otp\":\"" + otps.generateAndStore(email) + "\",\"newPassword\":\"%s\"}";
        mvc.perform(json(post("/api/auth/reset-password"), body.formatted("short"))).andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/auth/reset-password"), body.formatted("password2"))).andExpect(status().isOk());
        profile(email, token).andExpect(status().isUnauthorized());
        login(email, "password2").andExpect(status().isOk());
    }

    @Test
    void emailInUseCannotBeTaken() throws Exception {
        String victim = signUp();
        User user = newCustomer();
        as(user, json(put("/api/customer/profile/" + user.getId()), "{\"email\":\"" + victim.toUpperCase() + "\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void forgotPasswordDoesNotRevealWhoHasAnAccount() throws Exception {
        String known = signUp();
        for (String email : new String[]{known, "nobody@example.com"}) {
            mvc.perform(post("/api/auth/forgot-password").param("email", email)).andExpect(status().isOk());
        }
    }

    @Test
    void scriptsCannotBeUploadedAsImages() throws Exception {
        var svg = new MockMultipartFile("file", "x.svg", "image/svg+xml", "<svg onload='alert(1)'/>".getBytes());
        asAdmin(multipart("/api/admin/products/" + newProduct(10, 1).getId() + "/images").file(svg)).andExpect(status().isBadRequest());
    }

    @Test
    void publicTrackingShowsNoPersonalDetails() throws Exception {
        User user = newCustomer();
        var order = com.stack.ecom.entity.Order.emptyCartFor(user);
        order.setTrackingId(UUID.randomUUID());
        order.setAddress("1 Secret Street");
        orders.save(order);
        mvc.perform(get("/api/customer/cart/track/" + order.getTrackingId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.address").doesNotExist()).andExpect(jsonPath("$.userName").doesNotExist()).andExpect(jsonPath("$.amount").doesNotExist());
    }

    @Test
    void metricsAreNotPublic() throws Exception {
        mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(result -> { if (result.getResponse().getStatus() == 401) throw new AssertionError(); });
    }
}
