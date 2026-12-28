package com.contractguard.domain.impact;

import com.contractguard.domain.registry.Criticality;
import com.contractguard.domain.registry.ServiceStatus;
import java.util.UUID;

/** Datos del servicio en el momento del análisis; se conservan con el resultado. */
public record ServiceNode(UUID id, String name, String project, Criticality criticality, ServiceStatus status) {
}
