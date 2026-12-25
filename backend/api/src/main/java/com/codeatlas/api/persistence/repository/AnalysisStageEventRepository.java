package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.AnalysisStageEventEntity;
import com.codeatlas.api.persistence.entity.PipelineStage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisStageEventRepository extends JpaRepository<AnalysisStageEventEntity, UUID> {

    List<AnalysisStageEventEntity> findByAnalysisId(UUID analysisId);

    Optional<AnalysisStageEventEntity> findByAnalysisIdAndStage(UUID analysisId, PipelineStage stage);
}
