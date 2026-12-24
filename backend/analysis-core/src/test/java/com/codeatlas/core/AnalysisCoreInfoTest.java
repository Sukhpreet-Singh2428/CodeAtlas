package com.codeatlas.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnalysisCoreInfoTest {

    @Test
    void exposesModuleMetadata() {
        assertEquals("analysis-core", AnalysisCoreInfo.MODULE_NAME);
        assertEquals("0.1.0-SNAPSHOT", AnalysisCoreInfo.VERSION);
    }
}
