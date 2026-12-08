package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.OrderHasProduct;
import com.appdiev.ApiRest.models.id.OrderHasProductId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderHasProductRepository extends JpaRepository<OrderHasProduct, OrderHasProductId> {
}
