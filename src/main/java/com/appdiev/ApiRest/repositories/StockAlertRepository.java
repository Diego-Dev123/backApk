package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.StockAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StockAlertRepository extends JpaRepository<StockAlert, Long> {
    @Query("SELECT a FROM StockAlert a JOIN FETCH a.user WHERE a.product.id = :productId")
    List<StockAlert> findByProduct(Long productId);

    Optional<StockAlert> findByUserIdAndProductId(Long userId, Long productId);

    @Query("SELECT a.product.id FROM StockAlert a WHERE a.user.id = :userId")
    List<Long> productIdsOf(Long userId);

    @Modifying
    @Query("DELETE FROM StockAlert a WHERE a.user.id = :userId")
    int deleteAllByUser(Long userId);
}
