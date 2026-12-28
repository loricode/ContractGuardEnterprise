package com.contractguard.domain.analysis;

/**
 * Lugar donde un esquema vuelve a contenerse a sí mismo. Los cambios se informan una sola vez, en
 * {@code equivalentTo}; quien use un campo dentro de {@code repeated} también está afectado.
 */
public record RecursiveLocation(Element repeated, Element equivalentTo) {
}
