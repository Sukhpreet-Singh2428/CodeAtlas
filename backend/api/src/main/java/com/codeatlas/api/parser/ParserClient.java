package com.codeatlas.api.parser;

import com.codeatlas.core.resolver.ParsedFileResult;

import java.util.List;

/**
 * Port interface isolating the backend from the concrete syntax-parsing mechanism.
 */
public interface ParserClient {

    List<ParsedFileResult> parseFiles(List<ParserFileInput> files);
}
