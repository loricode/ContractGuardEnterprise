package com.contractguard.domain.analysis;

import java.util.Comparator;

/** Indicación informativa: no modifica la severidad de los cambios. */
public record PossibleRename(Element from, Element to, boolean typeChanged) implements Comparable<PossibleRename> {

    private static final Comparator<PossibleRename> ORDER = Comparator
            .comparing((PossibleRename rename) -> rename.from().operation())
            .thenComparing(rename -> rename.from().location())
            .thenComparing(rename -> rename.to().location());

    static boolean isLikely(String removed, String added) {
        var left = normalize(removed);
        var right = normalize(added);
        return !left.isEmpty() && !right.isEmpty() && (left.endsWith(right) || right.endsWith(left));
    }

    private static String normalize(String name) {
        return name.replaceAll("[_\\-.\\s]", "").toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public int compareTo(PossibleRename other) {
        return ORDER.compare(this, other);
    }
}
