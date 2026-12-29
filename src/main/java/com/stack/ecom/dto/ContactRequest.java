package com.stack.ecom.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContactRequest(
        @NotBlank(message = "Please enter your name")
        @Size(max = 100, message = "Please keep your name under 100 characters") String name,
        @NotBlank(message = "Please enter your email")
        @Email(message = "Please enter a valid email")
        @Size(max = 200, message = "Please enter a valid email") String email,
        @NotBlank(message = "Please write a message")
        @Size(max = 2000, message = "Please keep your message under 2,000 characters") String message) {
}
