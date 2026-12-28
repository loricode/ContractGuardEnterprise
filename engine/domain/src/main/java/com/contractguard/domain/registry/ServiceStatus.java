package com.contractguard.domain.registry;

public enum ServiceStatus {
    DEVELOPMENT,
    /** En funcionamiento: un cambio incompatible que lo afecte bloquea el Pull Request. */
    ACTIVE,
    RETIRED
}
