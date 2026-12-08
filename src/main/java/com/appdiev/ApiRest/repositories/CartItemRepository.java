package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @Query("SELECT c FROM CartItem c JOIN FETCH c.product p LEFT JOIN FETCH p.category WHERE c.userId = :userId ORDER BY c.createdAt")
    List<CartItem> findByUser(Long userId);

    Optional<CartItem> findByUserIdAndProductId(Long userId, Long productId);

    @Modifying
    @Query("DELETE FROM CartItem c WHERE c.userId = :userId AND c.product.id = :productId")
    int deleteOne(Long userId, Long productId);

    @Modifying
    @Query("DELETE FROM CartItem c WHERE c.userId = :userId")
    int deleteAllByUser(Long userId);

    // tras un pago aprobado: se quitan del carrito los productos comprados
    @Modifying
    @Query("DELETE FROM CartItem c WHERE c.userId = :userId AND c.product.id IN :productIds")
    int deleteProducts(Long userId, Collection<Long> productIds);
}
