package com.contractguard.application.github;

import java.util.UUID;

public interface AnalysisEvents {

    /** Avisa, ya confirmada la transacción, de que un análisis tiene resultados por publicar. */
    void analysisFinished(UUID analysisId);
}
