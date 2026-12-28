package com.stack.ecom.services.checkout;

import com.stack.ecom.entity.CartItems;
import com.stack.ecom.entity.Order;
import com.stack.ecom.repository.ProductRepository;
import com.stack.ecom.repository.ProductVariantRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/** A line with a chosen variant uses that variant's stock. Otherwise the product's own stock is used. */
@Service
public class StockService {

    private final ProductRepository products;
    private final ProductVariantRepository variants;

    public StockService(ProductRepository products, ProductVariantRepository variants) {
        this.products = products;
        this.variants = variants;
    }

    public long available(CartItems item) {
        if (item.getVariantId() == null) return item.getProduct().getStockQuantity();
        return variants.findById(item.getVariantId()).map(v -> v.getStockQuantity()).orElse(0L);
    }

    /** Takes stock for every line, or returns the first line that is short. The caller must then roll back. */
    public CartItems reserve(Order order) {
        for (CartItems item : inFixedOrder(order)) {
            int updated = item.getVariantId() == null
                    ? products.reserveStock(item.getProduct().getId(), item.getQuantity())
                    : variants.reserveStock(item.getVariantId(), item.getQuantity());
            if (updated == 0) return item;
        }
        return null;
    }

    public void release(Order order) {
        for (CartItems item : inFixedOrder(order)) {
            if (item.getVariantId() == null) products.releaseStock(item.getProduct().getId(), item.getQuantity());
            else variants.releaseStock(item.getVariantId(), item.getQuantity());
        }
    }

    /** The same order every time, so two checkouts sharing products cannot deadlock. */
    private static List<CartItems> inFixedOrder(Order order) {
        return CartPricing.itemsOf(order).stream()
                .sorted(Comparator.comparing((CartItems i) -> i.getVariantId() != null)
                        .thenComparing(i -> i.getVariantId() != null ? i.getVariantId() : i.getProduct().getId()))
                .toList();
    }
}
