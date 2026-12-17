package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.beta.pregel.Messages;
import org.neo4j.gds.beta.pregel.PregelComputation;
import org.neo4j.gds.beta.pregel.PregelSchema;
import org.neo4j.gds.beta.pregel.Reducer;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Optional;

/**
 * {@link KCorePregel} for graphs projected as undirected, where every
 * relationship counts in both directions.
 */
@PregelProcedure(name = "graphalytics.pregel.kcore_undirected", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class KCorePregelUndirected implements PregelComputation<KCorePregelConfig> {

    @Override
    public PregelSchema schema(KCorePregelConfig config) {
        return KCorePregel.schema();
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return KCorePregel.estimateDefinition(reducer().isEmpty(), isAsynchronous);
    }

    @Override
    public void compute(ComputeContext<KCorePregelConfig> context, Messages messages) {
        if (KCorePregel.compute(context, messages)) {
            context.sendToNeighbors(1.0);
        }
    }

    @Override
    public Optional<Reducer> reducer() {
        return Optional.of(new Reducer.Sum());
    }
}
