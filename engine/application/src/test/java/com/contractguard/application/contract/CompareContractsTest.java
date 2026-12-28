package com.contractguard.application.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.contractguard.domain.analysis.ContractComparator;
import com.contractguard.domain.contract.ApiContract;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class CompareContractsTest {

    private static final ApiContract EMPTY = new ApiContract("1", Map.of(), Map.of());
    private final ContractComparator comparator = new ContractComparator(List.of());

    @Test
    void reportsTheErrorsOfBothContracts() {
        ContractReader reader = source -> {
            throw new InvalidContractException(List.of("error en " + source));
        };

        var failure = catchThrowableOfType(InvalidComparisonException.class,
                () -> new CompareContracts(reader, comparator, Runnable::run).compare("base", "head"));

        assertThat(failure.baseErrors()).containsExactly("error en base");
        assertThat(failure.headErrors()).containsExactly("error en head");
    }

    @Test
    void readsBothContractsInParallel() {
        // Cada lectura espera a la otra: en serie, ninguna terminaría a tiempo.
        var bothStarted = new CountDownLatch(2);
        ContractReader reader = source -> {
            bothStarted.countDown();
            try {
                if (!bothStarted.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Las lecturas no coincidieron");
                }
            } catch (InterruptedException exception) {
                throw new IllegalStateException(exception);
            }
            return EMPTY;
        };
        var executor = Executors.newFixedThreadPool(2);
        try {
            assertThat(new CompareContracts(reader, comparator, executor).compare("a", "b").changes()).isEmpty();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void keepsTheOriginalUnexpectedError() {
        ContractReader reader = source -> {
            throw new IllegalStateException("fallo interno");
        };
        var failure = catchThrowableOfType(IllegalStateException.class,
                () -> new CompareContracts(reader, comparator, Runnable::run).compare("a", "b"));
        assertThat(failure).hasMessage("fallo interno");
    }
}
