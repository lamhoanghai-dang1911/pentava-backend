package com.nqt.shop.infrastructure.persistence.repository;

import com.nqt.shop.infrastructure.persistence.entity.TopupTransactionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TopupTransactionRepository extends JpaRepository<TopupTransactionEntity, Long> {
    Optional<TopupTransactionEntity> findByTransactionCode(String transactionCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TopupTransactionEntity t WHERE t.transactionCode = :transactionCode")
    Optional<TopupTransactionEntity> findByTransactionCodeForUpdate(@Param("transactionCode") String transactionCode);

    List<TopupTransactionEntity> findByUserIdOrderByCreatedAtDesc(Long userId);
}
