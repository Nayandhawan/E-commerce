package com.stack.ecom.controller;

import com.stack.ecom.dto.ContactRequest;
import com.stack.ecom.services.email.EmailService;
import com.stack.ecom.utils.AttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ContactController {

    private final EmailService emailService;
    private final AttemptLimiter limiter;

    public ContactController(EmailService emailService, AttemptLimiter limiter) {
        this.emailService = emailService;
        this.limiter = limiter;
    }

    /** Open to visitors, so each address can only send a few messages. */
    @PostMapping("/api/contact")
    public ResponseEntity<Void> contact(@Valid @RequestBody ContactRequest request, HttpServletRequest http) {
        String key = "contact:" + http.getRemoteAddr();
        limiter.check(key, 5);
        limiter.record(key);
        boolean sent = emailService.sendContactMessage(request.name().trim(), request.email().trim(), request.message().trim());
        return ResponseEntity.status(sent ? HttpStatus.NO_CONTENT : HttpStatus.SERVICE_UNAVAILABLE).build();
    }
}
