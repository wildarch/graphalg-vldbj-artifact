package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.TestGraph;

import java.util.Map;
import java.util.function.LongToDoubleFunction;
import java.util.function.LongUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Replacement for the assertLongValues/assertDoubleValues helpers that were removed from GDS's TestSupport.
 */
final class TestSupport {

    private TestSupport() {}

    static void assertLongValues(TestGraph graph, LongUnaryOperator actualValues, Map<String, Long> expected) {
        expected.forEach((variable, expectedValue) -> assertEquals(
                (long) expectedValue,
                actualValues.applyAsLong(graph.toMappedNodeId(variable)),
                variable
        ));
    }

    static void assertDoubleValues(
            TestGraph graph,
            LongToDoubleFunction actualValues,
            Map<String, Double> expected,
            double delta
    ) {
        expected.forEach((variable, expectedValue) -> assertEquals(
                expectedValue,
                actualValues.applyAsDouble(graph.toMappedNodeId(variable)),
                delta,
                variable
        ));
    }
}
