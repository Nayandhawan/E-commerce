package com.stack.gateway.filter;

import com.stack.gateway.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

    private MockServerWebExchange call(String path, String role) {
        JwtUtil jwt = mock(JwtUtil.class);
        when(jwt.isTokenValid("token")).thenReturn(true);
        when(jwt.extractUsername("token")).thenReturn("user@example.com");
        when(jwt.extractRole("token")).thenReturn(role);
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("Authorization", "Bearer token").header("X-User-Role", "ADMIN"));
        new JwtAuthenticationFilter(jwt).filter(exchange, e -> { forwarded.set(e); return Mono.empty(); }).block();
        return exchange;
    }

    @Test
    void customerCannotReachAdminRoutes() {
        assertThat(call("/api/admin/orders", "CUSTOMER").getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forwarded.get()).isNull();
    }

    @Test
    void adminCanReachAdminRoutes() {
        call("/api/admin/orders", "ADMIN");
        assertThat(forwarded.get()).isNotNull();
    }

    @Test
    void internalRoutesAreHidden() {
        assertThat(call("/api/internal/orders/place", "ADMIN").getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(forwarded.get()).isNull();
    }

    @Test
    void forgedRoleHeaderIsReplacedOrRemoved() {
        call("/api/customer/cart/1", "CUSTOMER");
        assertThat(forwarded.get().getRequest().getHeaders().get("X-User-Role")).containsExactly("CUSTOMER");
        call("/api/auth/login", "CUSTOMER");
        assertThat(forwarded.get().getRequest().getHeaders().get("X-User-Role")).isNull();
    }
}
