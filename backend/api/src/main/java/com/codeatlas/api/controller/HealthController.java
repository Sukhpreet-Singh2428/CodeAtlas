package com.codeatlas.api.controller;

import com.codeatlas.core.AnalysisCoreInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final String applicationName;

    public HealthController(@Value("${spring.application.name:codeatlas-api}") String applicationName) {
        this.applicationName = applicationName;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", applicationName,
                "coreModule", AnalysisCoreInfo.MODULE_NAME,
                "coreVersion", AnalysisCoreInfo.VERSION,
                "javaVersion", System.getProperty("java.version"),
                "timestamp", Instant.now().toString()
        ));
    }
}
