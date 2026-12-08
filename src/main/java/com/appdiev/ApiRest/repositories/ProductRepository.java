package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    // bloquea las filas en orden de id (evita interbloqueos entre checkouts)
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT p FROM Product p WHERE p.id IN :ids ORDER BY p.id")
    List<Product> lockAllByIds(java.util.Collection<Long> ids);

    List<Product> findByDeletedAtIsNullOrderByNameAsc();


    List<Product> findByCategoryId(Long idCategory);

    /** Productos activos cuya categoría también está activa. */
    List<Product> findByCategoryIdAndDeletedAtIsNullAndCategoryDeletedAtIsNull(Long idCategory);

    /** Todos los productos activos cuya categoría también está activa. */
    List<Product> findByDeletedAtIsNullAndCategoryDeletedAtIsNull();

    Optional<Product> findByIdAndDeletedAtIsNull(Long id);

    Optional<Product> findByIdAndDeletedAtIsNotNull(Long id);

    List<Product> findByDeletedAtIsNotNullOrderByDeletedAtDesc();
}
