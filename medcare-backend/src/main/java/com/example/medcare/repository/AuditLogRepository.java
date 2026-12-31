package com.example.medcare.repository;

import com.example.medcare.entity.AuditAction;
import com.example.medcare.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:action IS NULL OR a.action = :action)
              AND (:entityType IS NULL OR :entityType = '' OR UPPER(a.entityType) = UPPER(:entityType))
              AND (
                :query IS NULL OR :query = '' OR
                LOWER(a.actorName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(a.actorEmail) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(a.entityName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(COALESCE(a.details, '')) LIKE LOWER(CONCAT('%', :query, '%'))
              )
            """)
    Page<AuditLog> search(
            @Param("action") AuditAction action,
            @Param("entityType") String entityType,
            @Param("query") String query,
            Pageable pageable);
}
