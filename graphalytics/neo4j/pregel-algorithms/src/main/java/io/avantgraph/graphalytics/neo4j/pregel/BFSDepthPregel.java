package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.*;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Map;
import java.util.Optional;

/**
 * Breadth-First Search implementation conforming to the Graphalytics benchmark.
 *
 * <p>Records the depth at which each vertex was first discovered.
 */
@PregelProcedure(name = "graphalytics.pregel.bfs", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class BFSDepthPregel implements PregelComputation<BFSDepthPregelConfig> {

    private static final long UNREACHABLE = 9223372036854775807L;
    public static final String DEPTH = "DEPTH";

    @Override
    public PregelSchema schema(BFSDepthPregelConfig config) {
        return PregelSchema.from(new Element(DEPTH, ValueType.LONG));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(DEPTH, ValueType.LONG),
                reducer().isEmpty(),
                isAsynchronous
        );
    }

    @Override
    public void compute(ComputeContext<BFSDepthPregelConfig> context, Messages messages) {
        if (context.isInitialSuperstep()) {
            if (context.nodeId() == context.toInternalId(context.config().startNode())) {
            // For unit tests: if (context.nodeId() == context.config().startNode()) {
                context.setNodeValue(DEPTH, 0);
                context.sendToNeighbors(1);
                context.voteToHalt();
            } else {
                context.setNodeValue(DEPTH, UNREACHABLE);
            }
        } else if (messages.iterator().hasNext()) {
            long level = context.longNodeValue(DEPTH);
            if (level == UNREACHABLE) {
                level = messages.iterator().next().longValue();

                context.setNodeValue(DEPTH, level);
                context.sendToNeighbors(level + 1);
            }
        }
        context.voteToHalt();
    }

    @Override
    public Optional<Reducer> reducer() {
        return Optional.of(new Reducer() {
            @Override
            public double identity() {
                return -1;
            }

            @Override
            public double reduce(double current, double message) {
                return message;
            }
        });
    }
}