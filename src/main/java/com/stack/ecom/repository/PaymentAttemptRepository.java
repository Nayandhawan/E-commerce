package com.stack.ecom.repository;

import com.stack.ecom.entity.PaymentAttempt;
import com.stack.ecom.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Date;
import java.util.List;
import java.util.Optional;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

    @Query("SELECT p.orderId FROM PaymentAttempt p WHERE p.gatewayOrderId = :gatewayOrderId")
    Optional<Long> findOrderId(@Param("gatewayOrderId") String gatewayOrderId);

    boolean existsByGatewayOrderIdAndUserId(String gatewayOrderId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentAttempt p WHERE p.gatewayOrderId = :gatewayOrderId")
    Optional<PaymentAttempt> lockByGatewayOrderId(@Param("gatewayOrderId") String gatewayOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentAttempt p WHERE p.id = :id")
    Optional<PaymentAttempt> lockById(@Param("id") Long id);

    Optional<PaymentAttempt> findFirstByOrderIdAndStatus(Long orderId, PaymentStatus status);

    Optional<PaymentAttempt> findFirstByOrderIdAndStatusAndAmountInPaiseOrderByIdDesc(
            Long orderId, PaymentStatus status, Long amountInPaise);

    @Query("SELECT p.gatewayOrderId FROM PaymentAttempt p WHERE p.status = com.stack.ecom.enums.PaymentStatus.CREATED AND p.createdAt BETWEEN :from AND :to ORDER BY p.id")
    List<String> findUnfinished(@Param("from") Date from, @Param("to") Date to);

    @Query("SELECT p.id FROM PaymentAttempt p WHERE p.status = :status ORDER BY p.id")
    List<Long> findIdsByStatus(@Param("status") PaymentStatus status);
}
