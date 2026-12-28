package com.contractguard.domain.impact;

import com.contractguard.domain.contract.HttpMethod;

/** @param suite suite registrada por el consumidor, o {@code null} si no declaró ninguna */
public record RecommendedTest(String consumer, HttpMethod method, String path, String suite) {
}
