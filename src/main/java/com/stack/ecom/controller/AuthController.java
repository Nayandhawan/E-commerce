package com.stack.ecom.controller;

import com.stack.ecom.dto.AuthenticationRequest;
import com.stack.ecom.dto.LoginResponse;
import com.stack.ecom.dto.SignupRequest;
import com.stack.ecom.dto.UserDto;
import com.stack.ecom.entity.User;
import com.stack.ecom.repository.UserRepository;
import com.stack.ecom.services.auth.AuthService;
import com.stack.ecom.services.auth.SessionService;
import com.stack.ecom.dto.PasswordResetRequest;
import com.stack.ecom.utils.AttemptLimiter;
import com.stack.ecom.utils.JwtUtil;
import com.stack.ecom.utils.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.AuthenticationException;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;


@RestController
public class AuthController {

    private static final String REFRESH_COOKIE = "shopkart_refresh";

    private final AuthenticationManager authenticationManager;
    private final SessionService sessions;
    private final SecurityUtils securityUtils;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final AuthService authService;
    private final AttemptLimiter limiter;

    public AuthController(AuthenticationManager authenticationManager,
                          SessionService sessions,
                          SecurityUtils securityUtils,
                          UserRepository userRepository,
                          JwtUtil jwtUtil,
                          AuthService authService,
                          AttemptLimiter limiter) {
        this.limiter = limiter;
        this.authenticationManager = authenticationManager;
        this.sessions = sessions;
        this.securityUtils = securityUtils;
        this.userRepository = userRepository;
        this.jwtUtil = jwtUtil;
        this.authService = authService;
    }

    @PostMapping("/api/auth/login")
    public ResponseEntity<LoginResponse> createAuthenticationToken(
            @Valid @RequestBody AuthenticationRequest request, HttpServletRequest http) {

        String email = request.getUsername().trim().toLowerCase();
        String accountKey = "login:" + http.getRemoteAddr() + ":" + email;
        String addressKey = "login:" + http.getRemoteAddr();
        limiter.check(accountKey, 5);
        limiter.check(addressKey, 50);

        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.getPassword()));
        } catch (AuthenticationException e) {
            limiter.record(accountKey);
            limiter.record(addressKey);
            throw e;
        }
        limiter.clear(accountKey);

        User user = userRepository.findFirstByEmail(email).orElseThrow();
        return signedIn(user, sessions.start(user.getId()), http);
    }

    /** Swaps the refresh cookie for a new access token and a new cookie. */
    @PostMapping("/api/auth/refresh")
    public ResponseEntity<LoginResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token,
                                                 HttpServletRequest http) {
        return sessions.refresh(token)
                .flatMap(session -> userRepository.findById(session.userId()).map(user -> signedIn(user, session, http)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO, http)).build());
    }

    @PostMapping("/api/auth/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String token, HttpServletRequest http) {
        sessions.end(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO, http)).build();
    }

    @PostMapping("/api/auth/logout-all")
    public ResponseEntity<Void> logoutEverywhere(HttpServletRequest http) {
        sessions.endAll(securityUtils.getCurrentUserId());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO, http)).build();
    }

    private ResponseEntity<LoginResponse> signedIn(User user, SessionService.Refreshed session, HttpServletRequest http) {
        String jwt = jwtUtil.generateToken(user.getId(), session.sessionId());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), SessionService.LIFETIME, http))
                .body(new LoginResponse(user.getId(), user.getRole().name(), jwt, user.getName(), user.getEmail()));
    }

    /** Page scripts can't read this cookie, and other sites can't make the browser send it. */
    private static String cookie(String value, Duration age, HttpServletRequest http) {
        return ResponseCookie.from(REFRESH_COOKIE, value).path("/api/auth").maxAge(age)
                .httpOnly(true).secure(http.isSecure()).sameSite("Strict").build().toString();
    }

    @PostMapping("/api/auth/signup")
    public ResponseEntity<?> signupUser(@Valid @RequestBody SignupRequest signupRequest) {
        if (authService.hasUserWithEmail(signupRequest.getEmail())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("User already exists with this email");
        }
        UserDto userDto = authService.createUser(signupRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(userDto);
    }

    /** Always answers the same way, so it cannot be used to find out who has an account. */
    @PostMapping("/api/auth/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestParam String email, HttpServletRequest http) {
        String key = "otp:" + http.getRemoteAddr();
        limiter.check(key, 5);
        limiter.record(key);
        authService.sendPasswordResetOtp(email.trim().toLowerCase());
        return ResponseEntity.ok("If this email has an account, an OTP has been sent");
    }

    @PostMapping("/api/auth/verify-otp")
    public ResponseEntity<?> verifyOtp(@RequestParam String email, @RequestParam String otp) {
        if (authService.verifyOtp(email.trim(), otp)) {
            return ResponseEntity.ok("OTP valid");
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid or expired OTP");
    }

    @PostMapping("/api/auth/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody PasswordResetRequest request) {
        if (authService.resetPassword(request.email().trim(), request.otp(), request.newPassword())) {
            return ResponseEntity.ok("Password reset successful");
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid or expired OTP");
    }
}
