package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.DependencyEntity;
import com.codeatlas.core.graph.ResolutionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DependencyRepository extends JpaRepository<DependencyEntity, UUID> {

    List<DependencyEntity> findByAnalysisId(UUID analysisId);

    List<DependencyEntity> findByAnalysisIdAndResolutionStatus(UUID analysisId, ResolutionStatus status);

    List<DependencyEntity> findByAnalysisIdAndSourceFileIdOrderBySourceLineAscSourceColumnAsc(UUID analysisId, UUID sourceFileId);

    List<DependencyEntity> findByAnalysisIdAndTargetFileIdOrderBySourceLineAscSourceColumnAsc(UUID analysisId, UUID targetFileId);
}
