package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.OrderPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderPaymentRepository extends JpaRepository<OrderPayment, Long> {
    Optional<OrderPayment> findByMpPaymentId(Long mpPaymentId);
}
