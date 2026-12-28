package com.contractguard.domain.risk;

import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.impact.Impact;

public record ChangeEvaluation(ContractComparison comparison, Impact impact, RiskScore risk, GateResult gate) {
}
