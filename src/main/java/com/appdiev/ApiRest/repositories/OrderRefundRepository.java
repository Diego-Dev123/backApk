package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.OrderRefund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface OrderRefundRepository extends JpaRepository<OrderRefund, Long> {

    List<OrderRefund> findByOrderIdOrderByCreatedAtDesc(Long orderId);

    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM OrderRefund r WHERE r.status = 'approved' AND r.createdAt >= :from AND r.createdAt < :to")
    BigDecimal sumBetween(LocalDateTime from, LocalDateTime to);

    @Query("SELECT COALESCE(SUM(r.restockedCost), 0) FROM OrderRefund r WHERE r.status = 'approved' AND r.createdAt >= :from AND r.createdAt < :to")
    BigDecimal restockedCostBetween(LocalDateTime from, LocalDateTime to);

    @Query("SELECT COUNT(r) FROM OrderRefund r WHERE r.status = 'approved' AND r.createdAt >= :from AND r.createdAt < :to")
    long countBetween(LocalDateTime from, LocalDateTime to);
}
