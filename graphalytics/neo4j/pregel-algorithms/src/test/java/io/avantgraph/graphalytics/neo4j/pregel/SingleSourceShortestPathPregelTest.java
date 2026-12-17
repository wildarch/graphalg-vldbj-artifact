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
class SingleSourceShortestPathPregelTest {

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
              (a)-[:TYPE {weight: 0.5}]->(b),
              (a)-[:TYPE {weight: 5.0}]->(c),
              (a)-[:TYPE {weight: 5.0}]->(d),
              (b)-[:TYPE {weight: 0.5}]->(e),
              (c)-[:TYPE {weight: 2.0}]->(d),
              (e)-[:TYPE {weight: 0.5}]->(f),
              (f)-[:TYPE {weight: 0.5}]->(c),
              (f)-[:TYPE {weight: 23.0}]->(j),
              (g)-[:TYPE {weight: 1.0}]->(a),
              (g)-[:TYPE {weight: 3.2}]->(h),
              (h)-[:TYPE {weight: 0.2}]->(j),
              (i)-[:TYPE {weight: 0.1}]->(j),
              (j)-[:TYPE {weight: 8.0}]->(g)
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
                (k:Node),
                (l:Node),
                (a)-[:TYPE {weight: 0.5}]->(b),
                (a)-[:TYPE {weight: 5.0}]->(c),
                (a)-[:TYPE {weight: 5.0}]->(d),
                (a)-[:TYPE {weight: 1.0}]->(g),
                (b)-[:TYPE {weight: 0.5}]->(e),
                (c)-[:TYPE {weight: 2.0}]->(d),
                (c)-[:TYPE {weight: 0.5}]->(f),
                (e)-[:TYPE {weight: 0.5}]->(f),
                (f)-[:TYPE {weight: 23.0}]->(j),
                (g)-[:TYPE {weight: 3.2}]->(h),
                (g)-[:TYPE {weight: 8.0}]->(j),
                (h)-[:TYPE {weight: 0.2}]->(j),
                (i)-[:TYPE {weight: 0.1}]->(j),
                (k)-[:TYPE {weight: 3.4}]->(l)
            """;

    @Inject
    private TestGraph graphalyticsDirectedGraph;

    @Inject
    private TestGraph graphalyticsUndirectedGraph;

    @Test
    void graphalyticsDirected() {
        var config = ImmutableSingleSourceShortestPathPregelConfig.builder()
                .maxIterations(10)
                .startNode(graphalyticsDirectedGraph.toMappedNodeId("a"))
                .relationshipWeightProperty("weight")
                .build();

        var pregelJob = Pregel.create(
                graphalyticsDirectedGraph,
                config,
                new SingleSourceShortestPathPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");

        var expected = Map.of(
                "a", 0.0,
                "b", 0.5,
                "c", 2.0,
                "d", 4.0,
                "e", 1.0,
                "f", 1.5,
                "g", 32.5,
                "h", 35.7,
                "i", Double.POSITIVE_INFINITY,
                "j", 24.5
        );

        TestSupport.assertDoubleValues(
                graphalyticsDirectedGraph,
                (nodeId) -> result.nodeValues().doubleValue(SingleSourceShortestPathPregel.DISTANCE, nodeId),
                expected,
                0.0001);
    }

    @Test
    void graphalyticsUndirected() {
        var config = ImmutableSingleSourceShortestPathPregelConfig.builder()
                .maxIterations(10)
                .startNode(graphalyticsUndirectedGraph.toMappedNodeId("a"))
                .relationshipWeightProperty("weight")
                .build();

        var pregelJob = Pregel.create(
                graphalyticsUndirectedGraph,
                config,
                new SingleSourceShortestPathPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");

        var expected = Map.ofEntries(
                Map.entry("a", 0.0),
                Map.entry("b", 0.5),
                Map.entry("c", 2.0),
                Map.entry("d", 4.0),
                Map.entry("e", 1.0),
                Map.entry("f", 1.5),
                Map.entry("g", 1.0),
                Map.entry("h", 4.2),
                Map.entry("i", 4.5),
                Map.entry("j", 4.4),
                Map.entry("k", Double.POSITIVE_INFINITY),
                Map.entry("l", Double.POSITIVE_INFINITY)
        );

        TestSupport.assertDoubleValues(
                graphalyticsUndirectedGraph,
                (nodeId) -> result.nodeValues().doubleValue(SingleSourceShortestPathPregel.DISTANCE, nodeId),
                expected,
                0.0001);
    }
}
