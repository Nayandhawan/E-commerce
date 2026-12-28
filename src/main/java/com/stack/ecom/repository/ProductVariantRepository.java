package com.stack.ecom.repository;

import com.stack.ecom.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {
    List<ProductVariant> findAllByProductId(Long productId);

    @Modifying
    @Query(value = "UPDATE product_variants SET stock_quantity = stock_quantity - :quantity WHERE id = :id AND stock_quantity >= :quantity", nativeQuery = true)
    int reserveStock(@Param("id") Long id, @Param("quantity") long quantity);

    @Modifying
    @Query(value = "UPDATE product_variants SET stock_quantity = stock_quantity + :quantity WHERE id = :id", nativeQuery = true)
    int releaseStock(@Param("id") Long id, @Param("quantity") long quantity);
}
