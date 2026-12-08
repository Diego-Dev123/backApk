package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.Coupon;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CouponRepository extends JpaRepository<Coupon, Long> {
    Optional<Coupon> findByCodeIgnoreCaseAndDeletedAtIsNull(String code);

    // bloquea el cupón para contar usos sin carreras
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Coupon c WHERE UPPER(c.code) = UPPER(:code) AND c.deletedAt IS NULL")
    Optional<Coupon> lockByCode(String code);

    List<Coupon> findByDeletedAtIsNullOrderByCreatedAtDesc();
}
