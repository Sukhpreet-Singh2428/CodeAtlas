package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.AnalysisIssueEntity;
import com.codeatlas.api.persistence.entity.IssueSeverity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AnalysisIssueRepository extends JpaRepository<AnalysisIssueEntity, UUID> {

    List<AnalysisIssueEntity> findByAnalysisIdOrderBySeverityDescCreatedAtAsc(UUID analysisId);

    long countByAnalysisIdAndSeverity(UUID analysisId, IssueSeverity severity);
}
