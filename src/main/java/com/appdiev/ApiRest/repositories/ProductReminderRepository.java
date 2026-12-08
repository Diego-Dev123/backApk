package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.ProductReminder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ProductReminderRepository extends JpaRepository<ProductReminder, Long> {

    Optional<ProductReminder> findByUserIdAndProductId(Long userId, Long productId);

    @Query("SELECT r.product.id FROM ProductReminder r WHERE r.user.id = :userId AND r.notifiedAt IS NULL")
    List<Long> pendingProductIds(Long userId);

    // recordatorios cuyo producto ya salió o empezó su preventa
    @EntityGraph(attributePaths = {"user", "product"})
    @Query("SELECT r FROM ProductReminder r WHERE r.notifiedAt IS NULL AND r.product.deletedAt IS NULL AND (" +
            "(r.product.launchAt IS NOT NULL AND r.product.launchAt <= :now) OR " +
            "(r.product.presaleStartAt IS NOT NULL AND r.product.presaleStartAt <= :now AND r.product.presaleEndAt > :now) OR " +
            "(r.product.launchAt IS NULL AND r.product.presaleStartAt IS NULL))")
    List<ProductReminder> due(LocalDateTime now);

    void deleteByUserId(Long userId);
}
