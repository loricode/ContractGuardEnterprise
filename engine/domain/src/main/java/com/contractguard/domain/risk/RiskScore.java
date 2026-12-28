package com.contractguard.domain.risk;

import java.util.List;

/** Puntuación de 0 a 100 con los puntos que aporta cada factor. */
public record RiskScore(int score, RiskLevel level, List<Contribution> contributions) {

    public record Contribution(String factor, int points, int maximum, String explanation) {
    }

    public RiskScore {
        contributions = List.copyOf(contributions);
    }

    public static RiskScore none() {
        return of(List.of());
    }

    static RiskScore of(List<Contribution> contributions) {
        var score = contributions.stream().mapToInt(Contribution::points).sum();
        return new RiskScore(score, RiskLevel.of(score), contributions);
    }
}
