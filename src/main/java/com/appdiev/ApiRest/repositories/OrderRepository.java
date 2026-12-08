package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.Order;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order,Long> {

    /** Pedidos de un usuario, del más reciente al más antiguo, con dirección y productos en una sola consulta. */
    @EntityGraph(attributePaths = {"user", "address", "orderHasProducts", "orderHasProducts.product", "orderHasProducts.product.category"})
    List<Order> findByUserIdOrderByCreatedATDesc(Long idUser);

    /** Todos los pedidos, del más reciente al más antiguo, con dirección y productos en una sola consulta. */
    @EntityGraph(attributePaths = {"user", "address", "orderHasProducts", "orderHasProducts.product", "orderHasProducts.product.category"})
    List<Order> findAllByOrderByCreatedATDesc();

    // filtro del admin por estado
    @EntityGraph(attributePaths = {"user", "address", "orderHasProducts", "orderHasProducts.product", "orderHasProducts.product.category"})
    List<Order> findByStatusInOrderByCreatedATDesc(List<String> statuses);

    @EntityGraph(attributePaths = {"user", "address", "orderHasProducts", "orderHasProducts.product", "orderHasProducts.product.category"})
    Optional<Order> findWithDetailById(Long id);

    java.util.Optional<Order> findFirstByUserIdAndCartHashAndStatusOrderByCreatedATDesc(Long userId, String cartHash, String status);

    List<Order> findByStatusAndReservedUntilBefore(String status, java.time.LocalDateTime time);

    // pedidos cobrados en el rango (por fecha de pago; los viejos sin fecha usan la de creación)
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"orderHasProducts", "orderHasProducts.product"})
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT o FROM Order o WHERE o.status IN :statuses " +
            "AND COALESCE(o.paidAt, o.createdAT) >= :from AND COALESCE(o.paidAt, o.createdAT) < :to")
    List<Order> findPaidBetween(java.util.Collection<String> statuses, java.time.LocalDateTime from, java.time.LocalDateTime to);

    // compra verificada: pedidos entregados del usuario que incluyen el producto
    @org.springframework.data.jpa.repository.Query("SELECT o.id FROM Order o JOIN o.orderHasProducts i WHERE o.user.id = :userId " +
            "AND i.product.id = :productId AND o.status = 'ENTREGADO' ORDER BY o.deliveredAt DESC")
    List<Long> deliveredOrderIdsWithProduct(Long userId, Long productId);
}
