package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.SourceFileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SourceFileRepository extends JpaRepository<SourceFileEntity, UUID>, JpaSpecificationExecutor<SourceFileEntity> {

    List<SourceFileEntity> findByAnalysisIdOrderByRelativePathAsc(UUID analysisId);

    Optional<SourceFileEntity> findByAnalysisIdAndId(UUID analysisId, UUID id);

    Optional<SourceFileEntity> findByAnalysisIdAndRelativePath(UUID analysisId, String relativePath);

    Optional<SourceFileEntity> findFirstByAnalysisIdOrderByIncomingCountDescRelativePathAsc(UUID analysisId);

    List<SourceFileEntity> findByAnalysisIdAndSccGroupIdOrderByRelativePathAsc(UUID analysisId, UUID sccGroupId);

    long countByAnalysisId(UUID analysisId);
}
