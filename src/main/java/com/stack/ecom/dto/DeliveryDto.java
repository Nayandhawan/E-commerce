package com.stack.ecom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sent before payment, so an order can still be delivered if the browser closes after paying. */
public record DeliveryDto(
        @NotBlank(message = "Street is required") @Size(max = 100, message = "Street is too long") String street,
        @NotBlank(message = "City is required") @Size(max = 50, message = "City is too long") String city,
        @NotBlank(message = "State is required") @Size(max = 50, message = "State is too long") String state,
        @NotBlank(message = "PIN code is required") @Size(max = 12, message = "PIN code is too long") String zipCode,
        @Size(max = 30, message = "Country is too long") String country,
        @Size(max = 255, message = "Order note is too long") String orderDescription) {

    public String oneLine() {
        String place = street + ", " + city + ", " + state + " - " + zipCode;
        return country == null || country.isBlank() ? place : place + ", " + country;
    }
}
