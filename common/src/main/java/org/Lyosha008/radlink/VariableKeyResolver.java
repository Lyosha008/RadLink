package org.Lyosha008.radlink;

import java.util.Set;

final class VariableKeyResolver {
    private static final String EXPLICIT_PREFIX = "var:";

    private VariableKeyResolver() {}

    static String normalize(String rawName) {
        if (rawName == null) return "";
        String name = rawName.replace("${", "").replace("}", "").replace("$", "").trim();
        if (name.regionMatches(true, 0, EXPLICIT_PREFIX, 0, EXPLICIT_PREFIX.length())) {
            return name.substring(EXPLICIT_PREFIX.length()).trim();
        }
        return name;
    }

    static boolean isExplicitlyShared(String rawName) {
        if (rawName == null) return false;
        String reference = rawName.replace("${", "").replace("}", "").replace("$", "").trim();
        if (reference.regionMatches(true, 0, EXPLICIT_PREFIX, 0, EXPLICIT_PREFIX.length())) return true;
        String name = normalize(reference);
        return name.startsWith("global_") || name.indexOf(':') >= 0;
    }

    static String resolve(String rawName, String scopedName, Set<String> storedNames) {
        String name = normalize(rawName);
        if (isExplicitlyShared(rawName) || storedNames.contains(name)) return name;
        return scopedName;
    }
}