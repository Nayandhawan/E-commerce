package com.stack.ecom.dto;

/** One line of the cart a visitor filled before signing in. The server looks up the price itself. */
public record GuestCartItem(Long productId, Long variantId, long quantity) {
}
