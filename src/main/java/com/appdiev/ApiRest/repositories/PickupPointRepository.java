package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.PickupPoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PickupPointRepository extends JpaRepository<PickupPoint, Long> {
    List<PickupPoint> findByActiveTrueOrderByNameAsc();

    List<PickupPoint> findAllByOrderByActiveDescNameAsc();
}
