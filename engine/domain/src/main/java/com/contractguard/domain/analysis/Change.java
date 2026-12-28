package com.contractguard.domain.analysis;

import java.util.Comparator;

/**
 * @param previous valor anterior, o {@code null} si no existía
 * @param current  valor nuevo, o {@code null} si ya no existe
 */
public record Change(
        String rule, Severity severity, Element element, String previous, String current, String explanation)
        implements Comparable<Change> {

    private static final Comparator<String> NULLS_FIRST = Comparator.nullsFirst(Comparator.naturalOrder());

    private static final Comparator<Change> ORDER = Comparator
            .comparing((Change change) -> change.element().operation())
            .thenComparing(change -> change.element().scope())
            .thenComparing(change -> change.element().location())
            .thenComparing(Change::rule)
            .thenComparing(Change::previous, NULLS_FIRST)
            .thenComparing(Change::current, NULLS_FIRST)
            .thenComparing(Change::severity)
            .thenComparing(Change::explanation);

    @Override
    public int compareTo(Change other) {
        return ORDER.compare(this, other);
    }
}
