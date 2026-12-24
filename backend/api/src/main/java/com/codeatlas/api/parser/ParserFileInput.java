package com.codeatlas.api.parser;

import java.nio.file.Path;

/**
 * Input descriptor passed from Java to the isolated JS/TS parser adapter.
 */
public record ParserFileInput(
        String relativePath,
        Path absolutePath,
        String extension
) {
}
