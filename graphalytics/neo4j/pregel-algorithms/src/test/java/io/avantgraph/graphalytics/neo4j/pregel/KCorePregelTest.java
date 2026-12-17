package io.avantgraph.graphalytics.neo4j.pregel;

import org.junit.jupiter.api.Test;
import org.neo4j.gds.Orientation;
import org.neo4j.gds.TestGraph;
import org.neo4j.gds.beta.pregel.BasePregelComputation;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.core.concurrency.DefaultPool;
import org.neo4j.gds.extension.GdlExtension;
import org.neo4j.gds.extension.GdlGraph;
import org.neo4j.gds.extension.Inject;
import org.neo4j.gds.progress.tracking.ProgressTracker;
import org.neo4j.gds.termination.TerminationFlag;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@GdlExtension
class KCorePregelTest {
    // a, b and c form a 2-core, d only has outgoing relationships into it.
    // Removing f (out-degree 1) leaves e with out-degree 1.
    // g has no outgoing relationships, h only (parallel) ones to g.
    @GdlGraph(graphNamePrefix = "directed", indexInverse = true)
    private static final String DIRECTED_GRAPH = """
            CREATE
              (a:Node),
              (b:Node),
              (c:Node),
              (d:Node),
              (e:Node),
              (f:Node),
              (g:Node),
              (h:Node),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (b)-[:TYPE]->(a),
              (b)-[:TYPE]->(c),
              (c)-[:TYPE]->(a),
              (c)-[:TYPE]->(b),
              (d)-[:TYPE]->(a),
              (d)-[:TYPE]->(b),
              (e)-[:TYPE]->(d),
              (e)-[:TYPE]->(f),
              (f)-[:TYPE]->(e),
              (h)-[:TYPE]->(g),
              (h)-[:TYPE]->(g)
            """;

    // Triangle a, b, c with a tail c - d - e.
    @GdlGraph(graphNamePrefix = "undirected", orientation = Orientation.UNDIRECTED)
    private static final String UNDIRECTED_GRAPH = """
            CREATE
              (a:Node),
              (b:Node),
              (c:Node),
              (d:Node),
              (e:Node),
              (a)-[:TYPE]->(b),
              (b)-[:TYPE]->(c),
              (c)-[:TYPE]->(a),
              (c)-[:TYPE]->(d),
              (d)-[:TYPE]->(e)
            """;

    @Inject
    private TestGraph directedGraph;

    @Inject
    private TestGraph undirectedGraph;

    @Test
    void directed() {
        assertCore(directedGraph, new KCorePregel(), 0, Set.of("a", "b", "c", "d", "e", "f"));
        assertCore(directedGraph, new KCorePregel(), 1, Set.of("a", "b", "c", "d", "e", "f"));
        assertCore(directedGraph, new KCorePregel(), 2, Set.of("a", "b", "c", "d"));
        assertCore(directedGraph, new KCorePregel(), 3, Set.of());
    }

    @Test
    void undirected() {
        assertCore(undirectedGraph, new KCorePregelUndirected(), 1, Set.of("a", "b", "c", "d", "e"));
        assertCore(undirectedGraph, new KCorePregelUndirected(), 2, Set.of("a", "b", "c"));
        assertCore(undirectedGraph, new KCorePregelUndirected(), 3, Set.of());
    }

    private static void assertCore(
            TestGraph graph,
            BasePregelComputation<KCorePregelConfig> computation,
            int k,
            Set<String> expected
    ) {
        var config = ImmutableKCorePregelConfig.builder().k(k).build();
        var result = Pregel.create(
                graph,
                config,
                computation,
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        ).run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");

        var expectedIds = new HashSet<Long>();
        for (var variable : expected) {
            expectedIds.add(graph.toMappedNodeId(variable));
        }
        var actual = new HashSet<Long>();
        for (long node = 0; node < graph.nodeCount(); node++) {
            if (result.nodeValues().longValue(KCorePregel.CORE, node) == 1) {
                actual.add(node);
            }
        }
        assertEquals(expectedIds, actual, "k = " + k);
    }
}
