package com.contractguard.domain.contract;

/**
 * @param key  identidad dentro de la operación: la posición en los de ruta, el nombre en los demás
 * @param name nombre declarado, para mostrarlo
 */
public record Parameter(Location location, String key, String name, boolean required, SchemaNode schema) {

    public enum Location {
        PATH, QUERY, HEADER, COOKIE;

        public String label() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
