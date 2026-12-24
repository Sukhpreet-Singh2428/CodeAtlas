package com.codeatlas.core.resolver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight, zero-dependency holder and parser for TypeScript {@code compilerOptions.baseUrl}
 * and {@code compilerOptions.paths} aliases.
 */
public final class TsConfigPaths {

    private static final TsConfigPaths EMPTY = new TsConfigPaths("", Map.of());
    private static final Pattern BASE_URL_PATTERN = Pattern.compile("\"baseUrl\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern PATHS_BLOCK_PATTERN = Pattern.compile("\"paths\"\\s*:\\s*\\{([^}]*)\\}", Pattern.DOTALL);
    private static final Pattern PATH_ENTRY_PATTERN = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\\[([^\\]]*)\\]", Pattern.DOTALL);
    private static final Pattern QUOTED_STRING_PATTERN = Pattern.compile("\"([^\"]+)\"");

    private final String baseUrl;
    private final Map<String, List<String>> paths;

    public TsConfigPaths(String baseUrl, Map<String, List<String>> paths) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
        Map<String, List<String>> copy = new LinkedHashMap<>();
        if (paths != null) {
            for (Map.Entry<String, List<String>> entry : paths.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), List.copyOf(entry.getValue()));
                }
            }
        }
        this.paths = Collections.unmodifiableMap(copy);
    }

    public static TsConfigPaths empty() {
        return EMPTY;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public Map<String, List<String>> paths() {
        return paths;
    }

    public boolean isEmpty() {
        return baseUrl.isEmpty() && paths.isEmpty();
    }

    /**
     * Parses {@code baseUrl} and {@code paths} from raw {@code tsconfig.json} text,
     * safely stripping single-line ({@code //}) and block ({@code /* ... *\/}) comments
     * outside string literals.
     */
    public static TsConfigPaths parseJsonc(String rawContent) {
        if (rawContent == null || rawContent.isBlank()) {
            return EMPTY;
        }
        String stripped = stripJsonComments(rawContent);

        String baseUrl = "";
        Matcher baseMatcher = BASE_URL_PATTERN.matcher(stripped);
        if (baseMatcher.find()) {
            baseUrl = baseMatcher.group(1);
        }

        Map<String, List<String>> pathMap = new LinkedHashMap<>();
        Matcher pathsMatcher = PATHS_BLOCK_PATTERN.matcher(stripped);
        if (pathsMatcher.find()) {
            String block = pathsMatcher.group(1);
            Matcher entryMatcher = PATH_ENTRY_PATTERN.matcher(block);
            while (entryMatcher.find()) {
                String aliasPattern = entryMatcher.group(1);
                String targetsRaw = entryMatcher.group(2);
                List<String> targets = new ArrayList<>();
                Matcher targetMatcher = QUOTED_STRING_PATTERN.matcher(targetsRaw);
                while (targetMatcher.find()) {
                    targets.add(targetMatcher.group(1));
                }
                if (!targets.isEmpty()) {
                    pathMap.put(aliasPattern, targets);
                }
            }
        }

        return new TsConfigPaths(baseUrl, pathMap);
    }

    /**
     * Returns candidate project-relative paths matching {@code specifier}, plus whether the
     * specifier matched an explicit {@code paths} alias pattern.
     */
    public AliasMatch match(String specifier) {
        if (specifier == null || specifier.isBlank()) {
            return AliasMatch.none();
        }
        List<String> candidates = new ArrayList<>();
        boolean matchedExplicitAlias = false;

        for (Map.Entry<String, List<String>> entry : paths.entrySet()) {
            String pattern = entry.getKey();
            int starIdx = pattern.indexOf('*');
            if (starIdx >= 0) {
                String prefix = pattern.substring(0, starIdx);
                String suffix = pattern.substring(starIdx + 1);
                if (specifier.startsWith(prefix) && specifier.endsWith(suffix)
                        && specifier.length() >= prefix.length() + suffix.length()) {
                    matchedExplicitAlias = true;
                    String wildcard = specifier.substring(prefix.length(), specifier.length() - suffix.length());
                    for (String target : entry.getValue()) {
                        String substituted = target.replace("*", wildcard);
                        candidates.add(joinBaseUrl(substituted));
                    }
                }
            } else if (specifier.equals(pattern)) {
                matchedExplicitAlias = true;
                for (String target : entry.getValue()) {
                    candidates.add(joinBaseUrl(target));
                }
            }
        }

        return new AliasMatch(matchedExplicitAlias, candidates);
    }

    private String joinBaseUrl(String target) {
        String normalized = target.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        if (baseUrl.isEmpty()) {
            return normalized;
        }
        return baseUrl + "/" + normalized;
    }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String normalized = raw.trim().replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        if (normalized.equals(".")) {
            return "";
        }
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    static String stripJsonComments(String input) {
        StringBuilder out = new StringBuilder(input.length());
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            char next = i + 1 < input.length() ? input.charAt(i + 1) : '\0';

            if (inString) {
                out.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }

            if (c == '"') {
                inString = true;
                out.append(c);
            } else if (c == '/' && next == '/') {
                while (i < input.length() && input.charAt(i) != '\n') {
                    i++;
                }
                if (i < input.length()) {
                    out.append('\n');
                }
            } else if (c == '/' && next == '*') {
                i += 2;
                while (i + 1 < input.length() && !(input.charAt(i) == '*' && input.charAt(i + 1) == '/')) {
                    i++;
                }
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    public record AliasMatch(boolean matchedExplicitAlias, List<String> candidates) {
        private static final AliasMatch NONE = new AliasMatch(false, List.of());

        public static AliasMatch none() {
            return NONE;
        }
    }
}
