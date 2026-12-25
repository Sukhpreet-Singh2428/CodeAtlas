package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.SccGroupEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SccGroupRepository extends JpaRepository<SccGroupEntity, UUID> {

    List<SccGroupEntity> findByAnalysisIdOrderBySccIndexAsc(UUID analysisId);

    List<SccGroupEntity> findByAnalysisIdAndCyclicTrueOrderByMemberCountDescSccIndexAsc(UUID analysisId);
}
