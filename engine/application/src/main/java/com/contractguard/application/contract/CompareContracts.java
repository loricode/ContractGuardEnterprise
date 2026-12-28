package com.contractguard.application.contract;

import com.contractguard.domain.analysis.ContractComparator;
import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.contract.ApiContract;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/** Compara dos contratos sin guardar nada. */
public class CompareContracts {

    private record Reading(ApiContract contract, List<String> errors) {
    }

    private final ContractReader reader;
    private final ContractComparator comparator;
    private final Executor executor;

    public CompareContracts(ContractReader reader, ContractComparator comparator, Executor executor) {
        this.reader = reader;
        this.comparator = comparator;
        this.executor = executor;
    }

    /** @throws InvalidComparisonException con los errores de ambos contratos, no solo los del primero */
    public ContractComparison compare(String baseSource, String headSource) {
        var base = CompletableFuture.supplyAsync(() -> read(baseSource), executor);
        var head = CompletableFuture.supplyAsync(() -> read(headSource), executor);
        var baseReading = join(base);
        var headReading = join(head);
        if (!baseReading.errors().isEmpty() || !headReading.errors().isEmpty()) {
            throw new InvalidComparisonException(baseReading.errors(), headReading.errors());
        }
        return comparator.compare(baseReading.contract(), headReading.contract());
    }

    public ContractComparison compare(ApiContract base, ApiContract head) {
        return comparator.compare(base, head);
    }

    private Reading read(String source) {
        try {
            return new Reading(reader.read(source), List.of());
        } catch (InvalidContractException exception) {
            return new Reading(null, exception.errors());
        }
    }

    private static Reading join(CompletableFuture<Reading> reading) {
        try {
            return reading.join();
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw exception;
        }
    }
}
