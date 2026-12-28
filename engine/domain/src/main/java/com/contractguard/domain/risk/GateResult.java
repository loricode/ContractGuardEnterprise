package com.contractguard.domain.risk;

import java.util.List;

public record GateResult(Decision decision, List<String> reasons) {

    public enum Decision {
        PASSED, WARNING, BLOCKED
    }

    public GateResult {
        reasons = List.copyOf(reasons);
    }
}
