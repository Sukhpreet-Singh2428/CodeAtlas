package com.codeatlas.core.graph;

/**
 * Syntax classification for a dependency declaration extracted from JS/TS source.
 */
public enum DependencyKind {
    ES_DEFAULT,
    ES_NAMED,
    ES_NAMESPACE,
    ES_SIDE_EFFECT,
    ES_TYPE_ONLY,
    RE_EXPORT_NAMED,
    RE_EXPORT_ALL,
    DYNAMIC_STATIC,
    DYNAMIC_COMPUTED,
    REQUIRE_STATIC,
    REQUIRE_COMPUTED
}
