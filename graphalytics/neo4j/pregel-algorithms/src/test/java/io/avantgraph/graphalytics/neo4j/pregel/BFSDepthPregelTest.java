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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@GdlExtension
class BFSDepthPregelTest {

    @GdlGraph
    private static final String TEST_GRAPH =
            "CREATE" +
                    "  (a:Node)" +
                    ", (b:Node)" +
                    ", (c:Node)" +
                    ", (d:Node)" +
                    ", (e:Node)" +
                    ", (f:Node)" +
                    ", (g:Node)" +
                    ", (i:Node)" +
                    ", (a)-[:TYPE]->(b)" +
                    ", (a)-[:TYPE]->(c)" +
                    ", (b)-[:TYPE]->(d)" +
                    ", (c)-[:TYPE]->(d)" +
                    ", (d)-[:TYPE]->(e)" +
                    ", (d)-[:TYPE]->(f)" +
                    ", (e)-[:TYPE]->(g)" +
                    ", (f)-[:TYPE]->(g)";

    @GdlGraph(graphNamePrefix = "graphalyticsDirected")
    private static final String GRAPHALYTICS_DIRECTED_GRAPH = """
            CREATE
              (a:Node),
              (b:Node),
              (c:Node),
              (d:Node),
              (e:Node),
              (f:Node),
              (g:Node),
              (h:Node),
              (i:Node),
              (j:Node),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (b)-[:TYPE]->(c),
              (b)-[:TYPE]->(d),
              (b)-[:TYPE]->(e),
              (c)-[:TYPE]->(a),
              (d)-[:TYPE]->(f),
              (d)-[:TYPE]->(g),
              (d)-[:TYPE]->(h),
              (e)-[:TYPE]->(a),
              (e)-[:TYPE]->(b),
              (f)-[:TYPE]->(d),
              (f)-[:TYPE]->(h),
              (h)-[:TYPE]->(a),
              (h)-[:TYPE]->(b),
              (h)-[:TYPE]->(c),
              (i)-[:TYPE]->(j)
            """;

    @GdlGraph(graphNamePrefix = "graphalyticsUndirected", orientation = Orientation.UNDIRECTED)
    private static final String GRAPHALYTICS_UNDIRECTED_GRAPH = """
            CREATE
              (a:Node),
              (b:Node),
              (c:Node),
              (d:Node),
              (e:Node),
              (f:Node),
              (g:Node),
              (h:Node),
              (i:Node),
              (j:Node),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (a)-[:TYPE]->(e),
              (a)-[:TYPE]->(h),
              (b)-[:TYPE]->(c),
              (b)-[:TYPE]->(d),
              (b)-[:TYPE]->(e),
              (b)-[:TYPE]->(h),
              (c)-[:TYPE]->(h),
              (d)-[:TYPE]->(f),
              (d)-[:TYPE]->(g),
              (d)-[:TYPE]->(h),
              (f)-[:TYPE]->(h),
              (i)-[:TYPE]->(j)
            """;

    @Inject
    private TestGraph graph;

    @Inject
    private TestGraph graphalyticsDirectedGraph;

    @Inject
    private TestGraph graphalyticsUndirectedGraph;

    @Test
    void basic() {
        int maxIterations = 10;

        var config = ImmutableBFSDepthPregelConfig.builder()
                .maxIterations(maxIterations)
                .startNode(graph.toMappedNodeId("a"))
                .build();

        var pregelJob = Pregel.create(
                graph,
                config,
                new BFSDepthPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");
        assertEquals(4, result.ranIterations());

        var expected = Map.of(
                "a", 0L,
                "b", 1L,
                "c", 1L,
                "d", 2L,
                "e", 3L,
                "f", 3L,
                "g", 4L,
                "i", 9223372036854775807L
        );

        TestSupport.assertLongValues(graph, (nodeId) -> result.nodeValues().longValue(BFSDepthPregel.DEPTH, nodeId), expected);
    }

    @Test
    void graphalyticsDirected() {
        var config = ImmutableBFSDepthPregelConfig.builder()
                .maxIterations(10)
                .startNode(graphalyticsDirectedGraph.toMappedNodeId("a"))
                .build();

        var pregelJob = Pregel.create(
                graphalyticsDirectedGraph,
                config,
                new BFSDepthPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");
        assertEquals(4, result.ranIterations());

        var expected = Map.of(
                "a", 0L,
                "b", 1L,
                "c", 1L,
                "d", 2L,
                "e", 2L,
                "f", 3L,
                "g", 3L,
                "h", 3L,
                "i", 9223372036854775807L,
                "j", 9223372036854775807L
        );

        TestSupport.assertLongValues(
                graphalyticsDirectedGraph,
                (nodeId) -> result.nodeValues().longValue(BFSDepthPregel.DEPTH, nodeId), expected);
    }

    @Test
    void graphalyticsUndirected() {
        var config = ImmutableBFSDepthPregelConfig.builder()
                .maxIterations(10)
                .startNode(graphalyticsUndirectedGraph.toMappedNodeId("a"))
                .build();

        var pregelJob = Pregel.create(
                graphalyticsUndirectedGraph,
                config,
                new BFSDepthPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");
        assertEquals(4, result.ranIterations());

        var expected = Map.of(
                "a", 0L,
                "b", 1L,
                "c", 1L,
                "d", 2L,
                "e", 1L,
                "f", 2L,
                "g", 3L,
                "h", 1L,
                "i", 9223372036854775807L,
                "j", 9223372036854775807L
        );

        TestSupport.assertLongValues(
                graphalyticsUndirectedGraph,
                (nodeId) -> result.nodeValues().longValue(BFSDepthPregel.DEPTH, nodeId), expected);
    }
}
