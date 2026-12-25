package com.codeatlas.api.persistence.repository;

import com.codeatlas.api.persistence.entity.ProjectEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProjectRepository extends JpaRepository<ProjectEntity, UUID> {

    boolean existsByNameIgnoreCase(String name);

    Page<ProjectEntity> findByNameContainingIgnoreCase(String query, Pageable pageable);
}
