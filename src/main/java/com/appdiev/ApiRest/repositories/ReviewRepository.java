package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    @Query("SELECT r FROM Review r JOIN FETCH r.user WHERE r.product.id = :productId ORDER BY r.createdAt DESC")
    List<Review> findByProduct(Long productId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "product")
    List<Review> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Review> findByUserIdAndProductId(Long userId, Long productId);

    @Query("SELECT r.product.id FROM Review r WHERE r.user.id = :userId")
    List<Long> reviewedProductIds(Long userId);

    @Query("SELECT r FROM Review r JOIN FETCH r.user JOIN FETCH r.product ORDER BY r.createdAt DESC")
    List<Review> findAllForAdmin();
}
