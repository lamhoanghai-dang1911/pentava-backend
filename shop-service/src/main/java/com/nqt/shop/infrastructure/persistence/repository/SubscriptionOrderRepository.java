package com.nqt.shop.infrastructure.persistence.repository;

import com.nqt.shop.domain.model.TopupStatus;
import com.nqt.shop.infrastructure.persistence.entity.SubscriptionOrderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubscriptionOrderRepository extends JpaRepository<SubscriptionOrderEntity, Long> {

    Optional<SubscriptionOrderEntity> findByTransactionCode(String transactionCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM SubscriptionOrderEntity o WHERE o.transactionCode = :transactionCode")
    Optional<SubscriptionOrderEntity> findByTransactionCodeForUpdate(@Param("transactionCode") String transactionCode);

    List<SubscriptionOrderEntity> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<SubscriptionOrderEntity> findByStatusOrderByCreatedAtDesc(TopupStatus status);
}
