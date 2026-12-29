package com.stack.ecom.services.checkout;

import com.stack.ecom.entity.CartItems;
import com.stack.ecom.entity.Coupon;
import com.stack.ecom.entity.Order;
import com.stack.ecom.enums.CouponType;

import java.util.Date;
import java.util.List;

/** The only place where cart totals and coupon rules are worked out. */
public final class CartPricing {

    private CartPricing() {
    }

    /**
     * Recomputes the cart from its lines. A coupon that no longer qualifies is removed.
     *
     * @return why the coupon was removed, or null if nothing was removed
     */
    public static String refresh(Order cart) {
        String problem = cart.getCoupon() == null ? null : couponProblem(cart.getCoupon(), itemsOf(cart));
        if (problem != null) cart.setCoupon(null);

        long total = subtotal(itemsOf(cart));
        long discount = cart.getCoupon() == null ? 0 : discount(cart.getCoupon(), itemsOf(cart));
        cart.setTotalAmount(total);
        cart.setDiscount(discount);
        cart.setAmount(total - discount);
        return problem;
    }

    /** Why this coupon cannot be used on these items, or null if it can. */
    public static String couponProblem(Coupon coupon, List<CartItems> items) {
        if (coupon.getExpirationDate() != null && new Date().after(coupon.getExpirationDate())) return "Coupon has expired";
        List<CartItems> eligible = eligibleItems(coupon, items);
        if (eligible.isEmpty()) return "No eligible products in your cart for this coupon";
        if (coupon.getMinOrderAmount() != null && subtotal(eligible) < coupon.getMinOrderAmount()) {
            return "Minimum order amount of ₹" + coupon.getMinOrderAmount() + " required for this coupon";
        }
        return null;
    }

    public static List<CartItems> eligibleItems(Coupon coupon, List<CartItems> items) {
        return items.stream().filter(item -> isEligible(item, coupon)).toList();
    }

    public static long subtotal(List<CartItems> items) {
        return items.stream().mapToLong(item -> item.getPrice() * item.getQuantity()).sum();
    }

    public static List<CartItems> itemsOf(Order cart) {
        return cart.getCartItems() == null ? List.of() : cart.getCartItems();
    }

    /** What was bought, in words, for messages: "Yoga Mat and 2 more items". */
    public static String describe(Order order) {
        List<CartItems> items = itemsOf(order);
        // Empty only when every product in the order has been deleted
        if (items.isEmpty()) return "your order";
        String first = items.get(0).getProduct().getName();
        int more = items.size() - 1;
        return more == 0 ? first : first + " and " + more + (more == 1 ? " more item" : " more items");
    }

    private static long discount(Coupon coupon, List<CartItems> items) {
        long eligible = subtotal(eligibleItems(coupon, items));
        // Whole rupees, rounded half up
        long discount = (coupon.getDiscount() * eligible + 50) / 100;
        if (coupon.getCouponType() == CouponType.CAPPED_PERCENTAGE && coupon.getMaxDiscount() != null) {
            discount = Math.min(discount, coupon.getMaxDiscount());
        }
        return Math.max(0, Math.min(discount, eligible));
    }

    /** Product targeting takes precedence over category targeting. No targeting means everything qualifies. */
    private static boolean isEligible(CartItems item, Coupon coupon) {
        if (coupon.getApplicableProducts() != null && !coupon.getApplicableProducts().isEmpty()) {
            return coupon.getApplicableProducts().stream().anyMatch(p -> p.getId().equals(item.getProduct().getId()));
        }
        if (coupon.getApplicableCategories() != null && !coupon.getApplicableCategories().isEmpty()) {
            return item.getProduct().getCategory() != null && coupon.getApplicableCategories().stream()
                    .anyMatch(c -> c.getId().equals(item.getProduct().getCategory().getId()));
        }
        return true;
    }
}
