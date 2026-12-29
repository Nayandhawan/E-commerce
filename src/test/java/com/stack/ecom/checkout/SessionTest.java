package com.stack.ecom.checkout;

import com.jayway.jsonpath.JsonPath;
import com.stack.ecom.entity.UserSession;
import com.stack.ecom.repository.UserSessionRepository;
import com.stack.ecom.services.auth.SessionService;
import com.stack.ecom.utils.OtpStore;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SessionTest extends ShopTestSupport {

    record Login(Long userId, String token, Cookie cookie) {
    }

    @Autowired UserSessionRepository sessions;
    @Autowired SessionService service;
    @Autowired OtpStore otps;

    private String email;

    @BeforeEach
    void signUp() throws Exception {
        email = UUID.randomUUID() + "@example.com";
        mvc.perform(json(post("/api/auth/signup"), "{\"name\":\"Asha\",\"email\":\"" + email + "\",\"password\":\"password1\"}")).andExpect(status().isCreated());
    }

    private Login read(ResultActions result) throws Exception {
        MockHttpServletResponse response = result.andExpect(status().isOk()).andReturn().getResponse();
        String body = response.getContentAsString();
        return new Login(((Number) JsonPath.read(body, "$.userId")).longValue(), JsonPath.read(body, "$.token"), response.getCookie("shopkart_refresh"));
    }

    private Login login() throws Exception {
        return read(mvc.perform(json(post("/api/auth/login"), "{\"username\":\"" + email + "\",\"password\":\"password1\"}")));
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mvc.perform(post("/api/auth/refresh").cookie(cookie));
    }

    private ResultActions profile(Login login) throws Exception {
        return mvc.perform(get("/api/customer/profile/" + login.userId()).header("Authorization", "Bearer " + login.token()));
    }

    /** Moves the last refresh into the past, beyond the time allowed for a second tab. */
    private void letTimePass(Login login) {
        UserSession session = sessions.findByUserId(login.userId()).get(0);
        session.setRefreshedAt(Instant.now().minusSeconds(120));
        sessions.save(session);
    }

    @Test
    void refreshGivesANewTokenAndANewCookie() throws Exception {
        Login first = login();
        Login second = read(refresh(first.cookie()));
        assertThat(second.cookie().getValue()).isNotEqualTo(first.cookie().getValue());
        profile(second).andExpect(status().isOk());
        letTimePass(first);
        profile(read(refresh(second.cookie()))).andExpect(status().isOk());
    }

    @Test
    void scriptsAndOtherSitesCannotUseTheCookie() throws Exception {
        mvc.perform(json(post("/api/auth/login"), "{\"username\":\"" + email + "\",\"password\":\"password1\"}").secure(true))
                .andExpect(cookie().httpOnly("shopkart_refresh", true)).andExpect(cookie().secure("shopkart_refresh", true))
                .andExpect(cookie().path("shopkart_refresh", "/api/auth"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("SameSite=Strict")));
    }

    @Test
    void twoTabsCanRefreshAtTheSameTime() throws Exception {
        Login first = login();
        Login tabOne = read(refresh(first.cookie()));
        Login tabTwo = read(refresh(first.cookie()));
        assertThat(tabTwo.cookie().getValue()).isEqualTo(tabOne.cookie().getValue());
        profile(tabTwo).andExpect(status().isOk());
    }

    @Test
    void aStolenOldCookieEndsTheSessionForEveryone() throws Exception {
        Login first = login();
        Login second = read(refresh(first.cookie()));
        letTimePass(first);
        refresh(first.cookie()).andExpect(status().isUnauthorized());
        refresh(second.cookie()).andExpect(status().isUnauthorized());
        profile(second).andExpect(status().isUnauthorized());
    }

    @Test
    void changedOrMissingCookiesAreRefused() throws Exception {
        Login login = login();
        String[] parts = login.cookie().getValue().split("\\.");
        for (String bad : new String[]{"", "x", "1.0.x", parts[0] + ".5." + parts[2], (Long.parseLong(parts[0]) + 1) + ".0." + parts[2]}) {
            refresh(new Cookie("shopkart_refresh", bad)).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
        profile(login).andExpect(status().isOk());
    }

    @Test
    void loggingOutEndsTheAccessTokenToo() throws Exception {
        Login phone = login(), laptop = login();
        mvc.perform(post("/api/auth/logout").cookie(phone.cookie())).andExpect(status().isNoContent()).andExpect(cookie().maxAge("shopkart_refresh", 0));
        profile(phone).andExpect(status().isUnauthorized());
        refresh(phone.cookie()).andExpect(status().isUnauthorized());
        profile(laptop).andExpect(status().isOk());
    }

    @Test
    void loggingOutEverywhereEndsEverySession() throws Exception {
        Login phone = login(), laptop = login();
        mvc.perform(post("/api/auth/logout-all")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout-all").header("Authorization", "Bearer " + laptop.token())).andExpect(status().isNoContent());
        profile(phone).andExpect(status().isUnauthorized());
        refresh(laptop.cookie()).andExpect(status().isUnauthorized());
    }

    @Test
    void resettingThePasswordEndsEverySession() throws Exception {
        Login login = login();
        mvc.perform(json(post("/api/auth/reset-password"), "{\"email\":\"" + email + "\",\"otp\":\"" + otps.generateAndStore(email) + "\",\"newPassword\":\"password2\"}")).andExpect(status().isOk());
        refresh(login.cookie()).andExpect(status().isUnauthorized());
    }

    @Test
    void oldSessionsExpireAndAreDeleted() throws Exception {
        Login login = login();
        UserSession session = sessions.findByUserId(login.userId()).get(0);
        session.setExpiresAt(Instant.now().minusSeconds(1));
        sessions.save(session);
        profile(login).andExpect(status().isUnauthorized());
        service.deleteExpired();
        assertThat(sessions.findByUserId(login.userId())).isEmpty();
        refresh(login.cookie()).andExpect(status().isUnauthorized());
    }
}
