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

import static io.avantgraph.graphalytics.neo4j.pregel.TestSupport.assertLongValues;

@GdlExtension
class LabelPropagationPregelTest {

    @GdlGraph(graphNamePrefix = "graphalyticsDirected", indexInverse = true)
    private static final String GRAPHALYTICS_DIRECTED_GRAPH = """
            CREATE
              (a:Node {label:1}),
              (b:Node {label:2}),
              (c:Node {label:3}),
              (d:Node {label:4}),
              (e:Node {label:5}),
              (f:Node {label:6}),
              (g:Node {label:7}),
              (h:Node {label:8}),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (a)-[:TYPE]->(g),
              (b)-[:TYPE]->(a),
              (b)-[:TYPE]->(c),
              (c)-[:TYPE]->(a),
              (c)-[:TYPE]->(b),
              (d)-[:TYPE]->(e),
              (d)-[:TYPE]->(f),
              (e)-[:TYPE]->(d),
              (e)-[:TYPE]->(f),
              (e)-[:TYPE]->(g),
              (f)-[:TYPE]->(e),
              (f)-[:TYPE]->(g),
              (g)-[:TYPE]->(e),
              (g)-[:TYPE]->(f),
              (g)-[:TYPE]->(h),
              (h)-[:TYPE]->(f)
            """;

    @GdlGraph(graphNamePrefix = "graphalyticsUndirected", orientation = Orientation.UNDIRECTED)
    private static final String GRAPHALYTICS_UNDIRECTED_GRAPH = """
            CREATE
              (a:Node {label:1}),
              (b:Node {label:2}),
              (c:Node {label:3}),
              (d:Node {label:4}),
              (e:Node {label:5}),
              (f:Node {label:6}),
              (g:Node {label:7}),
              (h:Node {label:8}),
              (a)-[:TYPE]->(b),
              (a)-[:TYPE]->(c),
              (a)-[:TYPE]->(g),
              (b)-[:TYPE]->(c),
              (d)-[:TYPE]->(e),
              (d)-[:TYPE]->(f),
              (d)-[:TYPE]->(h),
              (e)-[:TYPE]->(f),
              (e)-[:TYPE]->(g),
              (e)-[:TYPE]->(h),
              (f)-[:TYPE]->(g),
              (f)-[:TYPE]->(h),
              (g)-[:TYPE]->(h)
            """;

    @Inject
    private TestGraph graphalyticsDirectedGraph;

    @Inject
    private TestGraph graphalyticsUndirectedGraph;

    @Test
    void graphalyticsDirected() {
        int maxIterations = 6;

        var config = ImmutableLabelPropagationPregelConfig.builder()
                .maxIterations(maxIterations)
                .initialLabelProperty("label")
                .build();

        var pregelJob = Pregel.create(
                graphalyticsDirectedGraph,
                config,
                new LabelPropagationPregel(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var nodeValues = pregelJob.run()
                .nodeValues()
                .longProperties(LabelPropagationPregel.LABEL);

        assertLongValues(graphalyticsDirectedGraph, nodeValues::get, Map.of(
                "a", 1L,
                "b", 1L,
                "c", 1L,
                "d", 5L,
                "e", 4L,
                "f", 4L,
                "g", 4L,
                "h", 4L
        ));
    }

    @Test
    void graphalyticsUndirected() {
        int maxIterations = 6;

        var config = ImmutableLabelPropagationPregelConfig.builder()
                .maxIterations(maxIterations)
                .initialLabelProperty("label")
                .build();

        var pregelJob = Pregel.create(
                graphalyticsUndirectedGraph,
                config,
                new LabelPropagationPregelUndirected(),
                DefaultPool.INSTANCE,
                ProgressTracker.NULL_TRACKER,
                TerminationFlag.RUNNING_TRUE
        );

        var nodeValues = pregelJob.run()
                .nodeValues()
                .longProperties(LabelPropagationPregelUndirected.LABEL);

        assertLongValues(graphalyticsUndirectedGraph, nodeValues::get, Map.of(
                "a", 1L,
                "b", 1L,
                "c", 1L,
                "d", 4L,
                "e", 4L,
                "f", 4L,
                "g", 4L,
                "h", 4L
        ));
    }
}
