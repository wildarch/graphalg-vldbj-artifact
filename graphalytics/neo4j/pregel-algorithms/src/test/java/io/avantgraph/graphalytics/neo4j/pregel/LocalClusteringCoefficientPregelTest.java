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
class LocalClusteringCoefficientPregelTest {
    @GdlGraph(graphNamePrefix = "graphalyticsDirected", indexInverse = true)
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
              (a)-[:TYPE]->(c),
              (a)-[:TYPE]->(e),
              (b)-[:TYPE]->(d),
              (b)-[:TYPE]->(e),
              (b)-[:TYPE]->(j),
              (c)-[:TYPE]->(a),
              (c)-[:TYPE]->(e),
              (c)-[:TYPE]->(h),
              (c)-[:TYPE]->(j),
              (e)-[:TYPE]->(c),
              (e)-[:TYPE]->(d),
              (e)-[:TYPE]->(h),
              (f)-[:TYPE]->(c),
              (f)-[:TYPE]->(d),
              (g)-[:TYPE]->(d),
              (h)-[:TYPE]->(a),
              (i)-[:TYPE]->(d)
            """;

    @GdlGraph(graphNamePrefix = "graphalyticsUndirected", orientation = Orientation.UNDIRECTED)
    private static final String GRAPHALYTICS_UNDIRECTED_GRAPH = """
          CREATE
            (b:Node),
            (c:Node),
            (d:Node),
            (e:Node),
            (f:Node),
            (g:Node),
            (h:Node),
            (i:Node),
            (j:Node),
            (b)-[:TYPE]->(c),
            (b)-[:TYPE]->(d),
            (c)-[:TYPE]->(d),
            (c)-[:TYPE]->(e),
            (c)-[:TYPE]->(h),
            (e)-[:TYPE]->(f),
            (e)-[:TYPE]->(h),
            (f)-[:TYPE]->(g),
            (f)-[:TYPE]->(h),
            (f)-[:TYPE]->(i),
            (f)-[:TYPE]->(j),
            (g)-[:TYPE]->(i)
            """;

    @Inject
    private TestGraph graphalyticsDirectedGraph;

    @Inject
    private TestGraph graphalyticsUndirectedGraph;

    @Test
    void graphalyticsDirected() {
        var config = ImmutableLocalClusteringCoefficientPregelConfig.builder()
                .maxIterations(3)
                .build();

        var pregelJob = Pregel.create(
                graphalyticsDirectedGraph,
                config,
                new LocalClusteringCoefficientPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");
        assertEquals(0, result.ranIterations());

        var expected = Map.of(
                "a", 0.666666666667,
                "b", 0.166666666667,
                "c", 0.15,
                "d", 0.05,
                "e", 0.25,
                "f", 0.0,
                "g", 0.0,
                "h", 0.833333333333,
                "i", 0.0,
                "j", 0.0
        );

        TestSupport.assertDoubleValues(
                graphalyticsDirectedGraph,
                (nodeId) -> result.nodeValues().doubleValue(LocalClusteringCoefficientPregel.LCC, nodeId), expected, 0.0001);
    }

    @Test
    void graphalyticsUndirected() {
        var config = ImmutableLocalClusteringCoefficientPregelConfig.builder().build();

        var pregelJob = Pregel.create(
                graphalyticsUndirectedGraph,
                config,
                new LocalClusteringCoefficientPregelUndirected(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var result = pregelJob.run();

        assertTrue(result.didConverge(), "Algorithm did not converge.");
        assertEquals(0, result.ranIterations());

        var expected = Map.of(
                "b", 1.0,
                "c", 0.3333333333333333,
                "d", 1.0,
                "e", 0.6666666666666666,
                "f", 0.2,
                "g", 1.0,
                "h", 0.6666666666666666,
                "i", 1.0,
                "j",0.0
        );

        TestSupport.assertDoubleValues(
                graphalyticsUndirectedGraph,
                (nodeId) -> result.nodeValues().doubleValue(LocalClusteringCoefficientPregel.LCC, nodeId),
                expected,
                0.0001);
    }
}
