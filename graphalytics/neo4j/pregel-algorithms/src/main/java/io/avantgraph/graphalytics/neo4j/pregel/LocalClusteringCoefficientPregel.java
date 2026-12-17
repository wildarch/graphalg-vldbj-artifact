package io.avantgraph.graphalytics.neo4j.pregel;

import com.carrotsearch.hppc.LongHashSet;
import com.carrotsearch.hppc.procedures.LongProcedure;
import org.apache.commons.lang3.mutable.MutableLong;
import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.BidirectionalPregelComputation;
import org.neo4j.gds.beta.pregel.Element;
import org.neo4j.gds.beta.pregel.Messages;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.beta.pregel.PregelSchema;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Map;

import static org.neo4j.gds.NodeProjection.LABEL_KEY;

@PregelProcedure(name = "graphalytics.pregel.lcc", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class LocalClusteringCoefficientPregel implements BidirectionalPregelComputation<LocalClusteringCoefficientPregelConfig> {

    public static final String LCC = "LCC";

    @Override
    public PregelSchema schema(LocalClusteringCoefficientPregelConfig config) {
        return PregelSchema.from(new Element(LCC, ValueType.DOUBLE));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(LCC, ValueType.DOUBLE),
                false,
                false
        );
    }

    @Override
    public void compute(ComputeContext.BidirectionalComputeContext<LocalClusteringCoefficientPregelConfig> context, Messages messages) {
        var neighbors = new LongHashSet(context.degree());
        context.forEachDistinctNeighbor(neighbors::add);
        context.forEachDistinctIncomingNeighbor(neighbors::add);
        long degree = neighbors.size();

        if (degree <= 1) {
            context.setNodeValue(LCC, 0.0);
            context.voteToHalt();
            return;
        }

        MutableLong count = new MutableLong();
        neighbors.forEach((LongProcedure) u -> {
            context.forEachNeighbor(u, w -> {
                if (neighbors.contains(w)) {
                    count.increment();
                }
            });
        });

        double lcc = count.doubleValue() / (degree * (degree - 1));
        context.setNodeValue(LCC, lcc);
        context.voteToHalt();
    }
}
