package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisRepository extends JpaRepository<AnalysisEntity, UUID> {

    Page<AnalysisEntity> findByProjectIdOrderByCreatedAtDesc(UUID projectId, Pageable pageable);

    Optional<AnalysisEntity> findFirstByProjectIdOrderBySnapshotNumberDesc(UUID projectId);

    Optional<AnalysisEntity> findFirstByProjectIdAndStatusInOrderByCreatedAtDesc(
            UUID projectId,
            List<AnalysisStatus> statuses
    );

    List<AnalysisEntity> findTop10ByOrderByCreatedAtDesc();

    @Query("SELECT COALESCE(MAX(a.snapshotNumber), 0) FROM AnalysisEntity a WHERE a.project.id = :projectId")
    int findMaxSnapshotNumberByProjectId(@Param("projectId") UUID projectId);
}
