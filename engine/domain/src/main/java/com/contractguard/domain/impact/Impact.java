package com.contractguard.domain.impact;

import java.util.List;

public record Impact(List<AffectedService> affected, List<RecommendedTest> recommendedTests) {

    public Impact {
        affected = List.copyOf(affected);
        recommendedTests = List.copyOf(recommendedTests);
    }

    public long directCount() {
        return affected.stream().filter(AffectedService::isDirect).count();
    }

    public long transitiveCount() {
        return affected.size() - directCount();
    }
}
