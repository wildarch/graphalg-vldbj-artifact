package io.avantgraph.graphalytics.neo4j.pregel;

import com.carrotsearch.hppc.LongHashSet;
import com.carrotsearch.hppc.procedures.LongProcedure;
import org.apache.commons.lang3.mutable.MutableDouble;
import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.*;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.beta.pregel.context.InitContext;
import org.neo4j.gds.beta.pregel.context.MasterComputeContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Map;
import java.util.Optional;

@PregelProcedure(name = "graphalytics.pregel.pr", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class PageRankPregel implements PregelComputation<PageRankPregelConfig> {

    static final String PAGE_RANK = "pagerank";
    static final String SINK = "sink";

    private LongHashSet sinks;
    private double redistributed;

    @Override
    public PregelSchema schema(PageRankPregelConfig config) {
        return PregelSchema.from(
                new Element(PAGE_RANK, ValueType.DOUBLE),
                new Element(SINK, ValueType.LONG));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(PAGE_RANK, ValueType.DOUBLE, SINK, ValueType.LONG),
                false,
                false
        );
    }

    @Override
    public void init(InitContext<PageRankPregelConfig> context) {
        context.setNodeValue(PAGE_RANK, 1.0 / context.nodeCount());
    }

    @Override
    public void compute(ComputeContext<PageRankPregelConfig> context, Messages messages) {
        double newRank = context.doubleNodeValue(PAGE_RANK);
        boolean sink = context.degree() == 0;

        if (context.isInitialSuperstep()) {
            if (sink) {
                context.setNodeValue(SINK, 1);
            } else {
                context.setNodeValue(SINK, 0);
            }

        } else {
            // compute new rank based on neighbour ranks
            double importance = 0;
            // importance is 0 for sinks.
            for (var message : messages) {
                importance += message;
            }

            var dampingFactor = context.config().dampingFactor();
            var teleport = (1 - dampingFactor) / context.nodeCount();

            newRank = teleport + (dampingFactor * importance) + redistributed;

            context.setNodeValue(PAGE_RANK, newRank);

        }

        if (!sink) {
            // 0 for sinks, so no point sending it.
            context.sendToNeighbors(newRank / context.degree());
        }
    }

    @Override
    public boolean masterCompute(MasterComputeContext<PageRankPregelConfig> context) {
        if (context.isInitialSuperstep()) {
            sinks = new LongHashSet();
            context.forEachNode(n -> {
                if (context.longNodeValue(n, SINK) == 1) {
                    sinks.add(n);
                }

                // Keep iterating.
                return true;
            });
        }

        // Compute value to redistribute
        var sum = new MutableDouble();
        sinks.forEach((LongProcedure) sink -> {
            double pr = context.doubleNodeValue(sink, PAGE_RANK);
            sum.add(pr);
        });
        redistributed = (context.config().dampingFactor() / context.nodeCount()) * sum.doubleValue();

        // Never mark as converged.
        return false;
    }

    @Override
    public Optional<Reducer> reducer() {
        return Optional.of(new Reducer.Sum());
    }

}
