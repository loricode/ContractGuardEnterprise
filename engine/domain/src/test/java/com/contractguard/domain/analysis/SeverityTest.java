package com.contractguard.domain.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SeverityTest {

    @Test
    void keepsTheWorstSeverityRegardlessOfOrder() {
        assertThat(Severity.WARNING.worst(Severity.BREAKING)).isEqualTo(Severity.BREAKING);
        assertThat(Severity.BREAKING.worst(Severity.WARNING)).isEqualTo(Severity.BREAKING);
        assertThat(Severity.COMPATIBLE.worst(Severity.WARNING)).isEqualTo(Severity.WARNING);
    }
}
