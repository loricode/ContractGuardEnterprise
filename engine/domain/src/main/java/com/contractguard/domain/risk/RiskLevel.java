package com.contractguard.domain.risk;

public enum RiskLevel {
    LOW, MEDIUM, HIGH, CRITICAL;

    public static RiskLevel of(int score) {
        if (score < 25) {
            return LOW;
        }
        if (score < 50) {
            return MEDIUM;
        }
        return score < 75 ? HIGH : CRITICAL;
    }
}
