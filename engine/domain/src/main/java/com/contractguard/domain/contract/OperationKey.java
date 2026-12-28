package com.contractguard.domain.contract;

import java.util.Comparator;
import java.util.Objects;

/** Identidad de una operación, independiente del nombre dado a los parámetros de ruta. */
public record OperationKey(HttpMethod method, String normalizedPath) implements Comparable<OperationKey> {

    private static final Comparator<OperationKey> ORDER =
            Comparator.comparing(OperationKey::normalizedPath).thenComparing(OperationKey::method);

    public OperationKey {
        Objects.requireNonNull(method);
        Objects.requireNonNull(normalizedPath);
    }

    public static OperationKey of(HttpMethod method, String path) {
        return new OperationKey(method, path.replaceAll("\\{[^/{}]*}", "{}"));
    }

    @Override
    public int compareTo(OperationKey other) {
        return ORDER.compare(this, other);
    }
}
