package com.stack.ecom.repository;

import com.stack.ecom.entity.UserSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserSessionRepository extends JpaRepository<UserSession, Long> {

    /** Two tabs may refresh at the same moment, so the second waits for the first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from UserSession s where s.id = :id")
    Optional<UserSession> lockById(Long id);

    boolean existsByIdAndUserIdAndExpiresAtAfter(Long id, Long userId, Instant now);

    List<UserSession> findByUserId(Long userId);

    @Modifying
    @Query("delete from UserSession s where s.userId = :userId")
    void deleteByUserId(Long userId);

    @Modifying
    @Query("delete from UserSession s where s.expiresAt < :now")
    int deleteExpired(Instant now);
}
