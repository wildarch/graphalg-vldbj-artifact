package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.BidirectionalPregelComputation;
import org.neo4j.gds.beta.pregel.Element;
import org.neo4j.gds.beta.pregel.Messages;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.beta.pregel.PregelSchema;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext.BidirectionalComputeContext;
import org.neo4j.gds.beta.pregel.context.InitContext.BidirectionalInitContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Map;

@PregelProcedure(name = "graphalytics.pregel.wcc", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class WeaklyConnectedComponentsPregel implements BidirectionalPregelComputation<WeaklyConnectedComponentsPregelConfig> {

    static final String LABEL = "LABEL";

    @Override
    public PregelSchema schema(WeaklyConnectedComponentsPregelConfig config) {
        return PregelSchema.from(new Element(LABEL, ValueType.LONG));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(LABEL, ValueType.LONG),
                reducer().isEmpty(),
                isAsynchronous
        );
    }

    @Override
    public void init(BidirectionalInitContext<WeaklyConnectedComponentsPregelConfig> context) {
        var labelProperty = context.config().initialLabelProperty();
        context.setNodeValue(LABEL, context.nodeProperties(labelProperty).longValue(context.nodeId()));
    }

    @Override
    public void compute(BidirectionalComputeContext<WeaklyConnectedComponentsPregelConfig> context, Messages messages) {
        long currentLabel = context.longNodeValue(LABEL);
        if (context.isInitialSuperstep()) {
            context.sendToNeighbors(currentLabel);
            context.sendToIncomingNeighbors(currentLabel);
            return;
        }

        // Pick the minimum label.
        long newLabel = currentLabel;
        for (var message : messages) {
            var neighbourLabel = message.longValue();
            if (neighbourLabel < newLabel) {
                newLabel = neighbourLabel;
            }
        }

        if (newLabel != currentLabel) {
            // Update ourselves and the neighbours if we changed the label.
            context.setNodeValue(LABEL, newLabel);
            context.sendToNeighbors(newLabel);
            context.sendToIncomingNeighbors(newLabel);
        } else {
            context.voteToHalt();
        }
    }
}
