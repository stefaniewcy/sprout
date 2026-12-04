package com.stefanie.sprout;

import com.intellij.util.text.VersionComparatorUtil;

final class DependencyCompatibility {
    private DependencyCompatibility() {}

    static boolean allows(String range, String version) {
        if (range == null || range.isBlank()) return true;
        if (version == null || version.isBlank()) return false;
        String value = range.trim();
        if (value.startsWith("[") || value.startsWith("(")) {
            if (!(value.endsWith("]") || value.endsWith(")"))) return false;
            String[] bounds = value.substring(1, value.length() - 1).split(",", -1);
            if (bounds.length == 1) return compare(version, bounds[0].trim()) == 0;
            if (bounds.length != 2) return false;
            String lower = bounds[0].trim(), upper = bounds[1].trim();
            return (lower.isEmpty() || (value.startsWith("[") ? compare(version, lower) >= 0 : compare(version, lower) > 0))
                    && (upper.isEmpty() || (value.endsWith("]") ? compare(version, upper) <= 0 : compare(version, upper) < 0));
        }
        return compare(version, value) >= 0;
    }

    private static int compare(String left, String right) {
        return VersionComparatorUtil.compare(left.replace(".RELEASE", ""), right.replace(".RELEASE", ""));
    }
}
