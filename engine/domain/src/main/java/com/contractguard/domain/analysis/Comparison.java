package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.Operation;
import com.contractguard.domain.contract.Parameter;
import com.contractguard.domain.contract.RequestBody;
import com.contractguard.domain.contract.Schema;

/** Par de elementos que las reglas evalúan. {@code base} o {@code head} es nulo si solo existe en un lado. */
public sealed interface Comparison {

    Element element();

    record OfOperation(Element element, Operation base, Operation head) implements Comparison {
    }

    record OfParameter(Element element, Parameter base, Parameter head) implements Comparison {
    }

    record OfRequestBody(Element element, RequestBody base, RequestBody head) implements Comparison {
    }

    record OfMediaType(Element element, String mediaType, boolean inBase, boolean inHead) implements Comparison {
    }

    record OfResponse(Element element, String status, boolean success, boolean inBase, boolean inHead,
                      boolean contentChanged) implements Comparison {
    }

    record OfProperty(Element element, Property base, Property head) implements Comparison {
    }

    /** Los esquemas ya están resueltos: no contienen referencias propias ni {@code allOf}. */
    record OfSchema(Element element, Schema base, Schema head, boolean alternativesChanged) implements Comparison {

        /** Sin tipo propio y con alternativas: su tipo real no puede evaluarse con certeza. */
        public boolean hasUnknownType() {
            return isUnknown(base) || isUnknown(head);
        }

        private static boolean isUnknown(Schema schema) {
            return schema.types().isEmpty() && schema.hasAlternatives();
        }
    }

    record Property(boolean required, String type) {
    }
}
