package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.ConsentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, Long> {
    List<ConsentRecord> findByUserIdOrderByCreatedAtDesc(Long userId);
}
