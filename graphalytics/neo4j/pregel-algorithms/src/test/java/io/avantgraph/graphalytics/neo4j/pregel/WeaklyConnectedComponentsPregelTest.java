package io.avantgraph.graphalytics.neo4j.pregel;

import org.junit.jupiter.api.Test;
import org.neo4j.gds.Orientation;
import org.neo4j.gds.TestGraph;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.core.concurrency.DefaultPool;
import org.neo4j.gds.extension.GdlExtension;
import org.neo4j.gds.extension.GdlGraph;
import org.neo4j.gds.extension.Inject;
import org.neo4j.gds.progress.tracking.ProgressTracker;
import org.neo4j.gds.termination.TerminationFlag;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

@GdlExtension
class WeaklyConnectedComponentsPregelTest {

    @GdlGraph(graphNamePrefix = "graphalyticsDirected", indexInverse = true)
    private static final String GRAPHALYTICS_DIRECTED_GRAPH = """
              CREATE
                (a:Node {id:1}),
                (b:Node {id:2}),
                (c:Node {id:3}),
                (d:Node {id:4}),
                (f:Node {id:6}),
                (g:Node {id:7}),
                (h:Node {id:8}),
                (i:Node {id:9}),
                (a)-[:TYPE]->(b),
                (a)-[:TYPE]->(c),
                (b)-[:TYPE]->(a),
                (b)-[:TYPE]->(c),
                (b)-[:TYPE]->(d),
                (d)-[:TYPE]->(b),
                (f)-[:TYPE]->(g),
                (f)-[:TYPE]->(h),
                (g)-[:TYPE]->(f),
                (i)-[:TYPE]->(c)
            """;

    @GdlGraph(graphNamePrefix = "graphalyticsUndirected", orientation = Orientation.UNDIRECTED)
    private static final String GRAPHALYTICS_UNDIRECTED_GRAPH = """
            CREATE
                (a:Node {id:1}),
                (b:Node {id:2}),
                (c:Node {id:3}),
                (d:Node {id:4}),
                (f:Node {id:6}),
                (g:Node {id:7}),
                (h:Node {id:8}),
                (i:Node {id:9}),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (b)-[:TYPE]->(c),
              (b)-[:TYPE]->(d),
              (c)-[:TYPE]->(i),
              (f)-[:TYPE]->(g),
              (f)-[:TYPE]->(h)
            """;

    @Inject
    private TestGraph graphalyticsDirectedGraph;

    @Inject
    private TestGraph graphalyticsUndirectedGraph;

    @Test
    void graphalyticsDirected() {
        var config = ImmutableWeaklyConnectedComponentsPregelConfig.builder()
                .maxIterations(10)
                .initialLabelProperty("id")
                .build();

        var pregelJob = Pregel.create(
                graphalyticsDirectedGraph,
                config,
                new WeaklyConnectedComponentsPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");

        var expected = Map.of(
                "a", 1L,
                "b", 1L,
                "c", 1L,
                "d", 1L,
                "f", 6L,
                "g", 6L,
                "h", 6L,
                "i", 1L
        );

        TestSupport.assertLongValues(
                graphalyticsDirectedGraph,
                (nodeId) -> result.nodeValues().longValue(WeaklyConnectedComponentsPregel.LABEL, nodeId),
                expected);
    }

    @Test
    void graphalyticsUndirected() {
        var config = ImmutableWeaklyConnectedComponentsPregelConfig.builder()
                .maxIterations(10)
                .initialLabelProperty("id")
                .build();

        var pregelJob = Pregel.create(
                graphalyticsUndirectedGraph,
                config,
                new WeaklyConnectedComponentsPregelUndirected(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");

        var expected = Map.of(
                "a", 1L,
                "b", 1L,
                "c", 1L,
                "d", 1L,
                "f", 6L,
                "g", 6L,
                "h", 6L,
                "i", 1L
        );

        TestSupport.assertLongValues(
                graphalyticsUndirectedGraph,
                (nodeId) -> result.nodeValues().longValue(WeaklyConnectedComponentsPregel.LABEL, nodeId),
                expected);
    }
}
