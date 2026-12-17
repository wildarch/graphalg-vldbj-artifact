package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.BidirectionalPregelComputation;
import org.neo4j.gds.beta.pregel.Element;
import org.neo4j.gds.beta.pregel.Messages;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.beta.pregel.PregelSchema;
import org.neo4j.gds.beta.pregel.Reducer;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.beta.pregel.context.ComputeContext.BidirectionalComputeContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Map;
import java.util.Optional;

/**
 * K-Core decomposition.
 * <p>
 * Computes the largest set of nodes in which every node has at least k
 * outgoing relationships (counting parallel relationships and self-loops) to
 * nodes in the set. Like the DuckDB reference implementation, a node without
 * any such relationship is never part of the core, even for k = 0.
 * <p>
 * Every node tracks the number of outgoing relationships to nodes that are
 * still in the core in {@link #DEGREE}. A node that drops below the threshold
 * leaves the core and sends a message along each of its incoming
 * relationships, so that the source nodes decrement their degree. Requires the
 * relationships to be indexed inverse.
 * <p>
 * {@link #CORE} is 1 for nodes in the core and 0 otherwise.
 */
@PregelProcedure(name = "graphalytics.pregel.kcore", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class KCorePregel implements BidirectionalPregelComputation<KCorePregelConfig> {

    public static final String CORE = "core";
    public static final String DEGREE = "degree";

    @Override
    public PregelSchema schema(KCorePregelConfig config) {
        return schema();
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return estimateDefinition(reducer().isEmpty(), isAsynchronous);
    }

    @Override
    public void compute(BidirectionalComputeContext<KCorePregelConfig> context, Messages messages) {
        if (compute((ComputeContext<KCorePregelConfig>) context, messages)) {
            context.sendToIncomingNeighbors(1.0);
        }
    }

    @Override
    public Optional<Reducer> reducer() {
        return Optional.of(new Reducer.Sum());
    }

    static PregelSchema schema() {
        return PregelSchema.from(
                new Element(CORE, ValueType.LONG),
                new Element(DEGREE, ValueType.LONG));
    }

    static MemoryEstimateDefinition estimateDefinition(boolean withoutReducer, boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(CORE, ValueType.LONG, DEGREE, ValueType.LONG),
                withoutReducer,
                isAsynchronous
        );
    }

    /**
     * Updates the degree of the node with the number of removed neighbours.
     * Returns true if the node just left the core, in which case the caller
     * must notify the nodes with a relationship to this node.
     */
    static boolean compute(ComputeContext<KCorePregelConfig> context, Messages messages) {
        context.voteToHalt();

        long degree;
        if (context.isInitialSuperstep()) {
            degree = context.degree();
        } else {
            if (context.longNodeValue(CORE) == 0) {
                return false;
            }

            degree = context.longNodeValue(DEGREE);
            for (var removed : messages) {
                degree -= removed.longValue();
            }
        }

        context.setNodeValue(DEGREE, degree);
        // A node needs at least one relationship into the core, see above.
        boolean inCore = degree >= Math.max(context.config().k(), 1);
        context.setNodeValue(CORE, inCore ? 1L : 0L);
        return !inCore;
    }
}
