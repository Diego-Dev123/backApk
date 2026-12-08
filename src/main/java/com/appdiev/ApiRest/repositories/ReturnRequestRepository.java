package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.ReturnRequest;
import com.appdiev.ApiRest.models.ReturnStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    // dueño de la devolución que tiene esta evidencia (ruta guardada tal cual: /uploads/returns/{id}/...)
    @org.springframework.data.jpa.repository.Query("SELECT r.user.id FROM ReturnRequest r JOIN r.evidences e WHERE e = :path")
    java.util.List<Long> findOwnerIdsByEvidence(@org.springframework.data.repository.query.Param("path") String path);

    @EntityGraph(attributePaths = {"order", "user", "items", "items.product"})
    List<ReturnRequest> findByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"order", "user", "items", "items.product"})
    List<ReturnRequest> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"order", "user", "items", "items.product"})
    List<ReturnRequest> findByStatusInOrderByCreatedAtDesc(Collection<ReturnStatus> statuses);

    @EntityGraph(attributePaths = {"order", "user", "items", "items.product"})
    Optional<ReturnRequest> findWithDetailById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReturnRequest r WHERE r.id = :id")
    Optional<ReturnRequest> lockById(Long id);

    @EntityGraph(attributePaths = {"items", "items.product"})
    List<ReturnRequest> findByOrderIdAndStatusIn(Long orderId, Collection<ReturnStatus> statuses);

    long countByStatusIn(Collection<ReturnStatus> statuses);
}
