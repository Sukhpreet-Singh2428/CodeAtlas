package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.WorkspaceSettingsEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceSettingsRepository extends JpaRepository<WorkspaceSettingsEntity, Short> {
}
