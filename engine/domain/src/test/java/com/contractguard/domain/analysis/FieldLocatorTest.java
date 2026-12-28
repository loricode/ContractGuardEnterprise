package com.contractguard.domain.analysis;

import static com.contractguard.domain.analysis.Contracts.object;
import static com.contractguard.domain.analysis.Contracts.type;
import static com.contractguard.domain.analysis.Contracts.withResponse;
import static org.assertj.core.api.Assertions.assertThat;

import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaReference;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FieldLocatorTest {

    @ParameterizedTest
    @CsvSource({
        "response.name, true", "response.nmae, false", "response.children[].children[].name, true",
        "response.name.first, false", "response.totals{}, true", "response.payment.card, true",
        "request.name, false"
    })
    void findsDeclaredFields(String field, boolean expected) {
        var category = object(Map.of(
                "name", type("string"),
                "children", Schema.builder().type("array").items(new SchemaReference("Category")).build(),
                "totals", Schema.builder().type("object").additionalProperties(type("integer")).build(),
                "payment", Schema.builder().oneOf(List.of(type("string"), type("object"))).build()));
        var contract = withResponse(new SchemaReference("Category"), Map.of("Category", category));

        assertThat(new FieldLocator(contract).exists(
                contract.operations().values().iterator().next(), field)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "email", "response", "response.", "response..a", "response.a[", "body.a", "response a"})
    void rejectsMalformedFields(String field) {
        assertThat(FieldLocator.isWellFormed(field)).isFalse();
    }
}
