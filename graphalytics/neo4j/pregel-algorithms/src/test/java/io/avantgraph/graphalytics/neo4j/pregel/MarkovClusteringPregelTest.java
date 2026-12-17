package io.avantgraph.graphalytics.neo4j.pregel;

import org.junit.jupiter.api.Test;
import org.neo4j.gds.TestGraph;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.beta.pregel.PregelResult;
import org.neo4j.gds.core.concurrency.DefaultPool;
import org.neo4j.gds.extension.GdlExtension;
import org.neo4j.gds.extension.GdlGraph;
import org.neo4j.gds.extension.Inject;
import org.neo4j.gds.progress.tracking.ProgressTracker;
import org.neo4j.gds.termination.TerminationFlag;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@GdlExtension
class MarkovClusteringPregelTest {
    // Two triangles {a, b, c} and {d, e, f} connected by c - d.
    @GdlGraph
    private static final String GRAPH = """
            CREATE
              (a:Node),
              (b:Node),
              (c:Node),
              (d:Node),
              (e:Node),
              (f:Node),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (b)-[:TYPE]->(a),
              (b)-[:TYPE]->(c),
              (c)-[:TYPE]->(a),
              (c)-[:TYPE]->(b),
              (c)-[:TYPE]->(d),
              (d)-[:TYPE]->(c),
              (d)-[:TYPE]->(e),
              (d)-[:TYPE]->(f),
              (e)-[:TYPE]->(d),
              (e)-[:TYPE]->(f),
              (f)-[:TYPE]->(d),
              (f)-[:TYPE]->(e)
            """;

    @Inject
    private TestGraph graph;

    private static final double TOL = 1e-12;

    @Test
    void singleIteration() {
        var result = run(1);

        // M0 has 1/2 in each column for a, b, e, f and 1/3 for c, d.
        // M1 = normalizeColumns(square(M0 * M0)).
        var expected = List.of(
                entry("a", "a", 25.0 / 42), entry("b", "a", 4.0 / 42), entry("c", "a", 9.0 / 42), entry("d", "a", 4.0 / 42),
                entry("a", "b", 4.0 / 42), entry("b", "b", 25.0 / 42), entry("c", "b", 9.0 / 42), entry("d", "b", 4.0 / 42),
                entry("a", "c", 9.0 / 90), entry("b", "c", 9.0 / 90), entry("c", "c", 64.0 / 90), entry("e", "c", 4.0 / 90), entry("f", "c", 4.0 / 90),
                entry("a", "d", 4.0 / 90), entry("b", "d", 4.0 / 90), entry("d", "d", 64.0 / 90), entry("e", "d", 9.0 / 90), entry("f", "d", 9.0 / 90),
                entry("c", "e", 4.0 / 42), entry("d", "e", 9.0 / 42), entry("e", "e", 25.0 / 42), entry("f", "e", 4.0 / 42),
                entry("c", "f", 4.0 / 42), entry("d", "f", 9.0 / 42), entry("e", "f", 4.0 / 42), entry("f", "f", 25.0 / 42)
        );
        assertMatrix(expected, result);
    }

    @Test
    void converges() {
        var result = run(20);

        // c attracts its triangle, d attracts the other one.
        var expected = List.of(
                entry("c", "a", 1.0), entry("c", "b", 1.0), entry("c", "c", 1.0),
                entry("d", "d", 1.0), entry("d", "e", 1.0), entry("d", "f", 1.0)
        );
        assertMatrix(expected, result);
    }

    private PregelResult run(int iterations) {
        var config = ImmutableMarkovClusteringPregelConfig.builder()
                .iterations(iterations)
                .maxIterations(2 * iterations + 2)
                .build();

        var result = Pregel.create(
                graph,
                config,
                new MarkovClusteringPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        ).run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");
        return result;
    }

    private record Entry(String src, String trg, double val) {}

    private static Entry entry(String src, String trg, double val) {
        return new Entry(src, trg, val);
    }

    private void assertMatrix(List<Entry> expected, PregelResult result) {
        // (src original id, trg original id) -> value
        var actual = new HashMap<Map.Entry<Long, Long>, Double>();
        for (long node = 0; node < graph.nodeCount(); node++) {
            long trg = graph.toOriginalNodeId(node);
            var src = result.nodeValues().longArrayValue(MarkovClusteringPregel.SRC, node);
            var val = result.nodeValues().doubleArrayValue(MarkovClusteringPregel.VAL, node);
            for (int i = 0; i < src.length; i++) {
                actual.put(Map.entry(src[i], trg), val[i]);
            }
        }

        assertEquals(expected.size(), actual.size(), "Number of non-zero entries");
        for (var e : expected) {
            var key = Map.entry(graph.toOriginalNodeId(e.src()), graph.toOriginalNodeId(e.trg()));
            var val = actual.get(key);
            assertNotNull(val, "Missing entry " + e);
            assertEquals(e.val(), val, TOL, "Value of " + e);
        }
    }
}
