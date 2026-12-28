package com.stack.ecom.controller;

import com.stack.ecom.dto.AuthenticationRequest;
import com.stack.ecom.dto.LoginResponse;
import com.stack.ecom.dto.SignupRequest;
import com.stack.ecom.dto.UserDto;
import com.stack.ecom.entity.User;
import com.stack.ecom.repository.UserRepository;
import com.stack.ecom.services.auth.AuthService;
import com.stack.ecom.dto.PasswordResetRequest;
import com.stack.ecom.utils.AttemptLimiter;
import com.stack.ecom.utils.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.AuthenticationException;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final AuthService authService;
    private final AttemptLimiter limiter;

    public AuthController(AuthenticationManager authenticationManager,
                          UserDetailsService userDetailsService,
                          UserRepository userRepository,
                          JwtUtil jwtUtil,
                          AuthService authService,
                          AttemptLimiter limiter) {
        this.limiter = limiter;
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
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

        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        Optional<User> optionalUser = userRepository.findFirstByEmail(userDetails.getUsername());

        if (optionalUser.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        User user = optionalUser.get();
        String jwt = jwtUtil.generateToken(user.getId());

        LoginResponse body = new LoginResponse(user.getId(), user.getRole().name(), jwt, user.getName(), user.getEmail());

        return ResponseEntity.ok()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .body(body);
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
