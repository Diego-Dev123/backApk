package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.Favorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {
    List<Favorite> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Favorite> findByUserIdAndProductId(Long userId, Long productId);

    @Modifying
    @Query("DELETE FROM Favorite f WHERE f.userId = :userId AND f.product.id = :productId")
    int deleteByUserAndProduct(Long userId, Long productId);

    @Modifying
    @Query("DELETE FROM Favorite f WHERE f.userId = :userId")
    int deleteAllByUser(Long userId);
}
