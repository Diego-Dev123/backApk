package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.CouponRedemption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.Optional;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, Long> {

    @Query("SELECT COUNT(r) FROM CouponRedemption r WHERE r.coupon.id = :couponId AND r.status IN :statuses")
    long countUses(Long couponId, Collection<String> statuses);

    @Query("SELECT COUNT(r) FROM CouponRedemption r WHERE r.coupon.id = :couponId AND r.userId = :userId AND r.status IN :statuses")
    long countUsesByUser(Long couponId, Long userId, Collection<String> statuses);

    Optional<CouponRedemption> findByOrderId(Long orderId);
}
