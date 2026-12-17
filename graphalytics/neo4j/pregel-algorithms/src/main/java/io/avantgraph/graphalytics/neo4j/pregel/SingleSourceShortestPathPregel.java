package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.Element;
import org.neo4j.gds.beta.pregel.Messages;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.beta.pregel.PregelComputation;
import org.neo4j.gds.beta.pregel.PregelSchema;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.beta.pregel.context.InitContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Map;

@PregelProcedure(name = "graphalytics.pregel.sssp", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class SingleSourceShortestPathPregel implements PregelComputation<SingleSourceShortestPathPregelConfig> {

    static final String DISTANCE = "DISTANCE";

    @Override
    public PregelSchema schema(SingleSourceShortestPathPregelConfig config) {
        return PregelSchema.from(new Element(DISTANCE, ValueType.DOUBLE));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(DISTANCE, ValueType.LONG),
                false,
                false
        );
    }

    @Override
    public void init(InitContext<SingleSourceShortestPathPregelConfig> context) {
        if (context.nodeId() == context.toInternalId(context.config().startNode())) {
        // For unit tests: if (context.nodeId() == context.config().startNode()) {
            context.setNodeValue(DISTANCE, 0.0);
        } else {
            context.setNodeValue(DISTANCE, Double.POSITIVE_INFINITY);
        }
    }

    @Override
    public void compute(ComputeContext<SingleSourceShortestPathPregelConfig> context, Messages messages) {
        if (context.isInitialSuperstep()) {
            if (context.nodeId() == context.toInternalId(context.config().startNode())) {
            // For unit tests: if (context.nodeId() == context.config().startNode()) {
                context.sendToNeighbors(0.0);
            }

            return;
        }

        double newDistance = context.doubleNodeValue(DISTANCE);
        boolean hasChanged = false;

        for (var message : messages) {
            if (message < newDistance) {
                newDistance = message;
                hasChanged = true;
            }
        }

        if (hasChanged) {
            context.setNodeValue(DISTANCE, newDistance);
            context.sendToNeighbors(newDistance);
        } else {
            context.voteToHalt();
        }
    }

    @Override
    public double applyRelationshipWeight(double message, double relationshipWeight) {
        return message + relationshipWeight;
    }
}
