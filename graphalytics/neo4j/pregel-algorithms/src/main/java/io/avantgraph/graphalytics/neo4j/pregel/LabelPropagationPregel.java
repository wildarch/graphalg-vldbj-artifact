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

import java.util.Arrays;
import java.util.Map;

import static org.neo4j.gds.NodeProjection.LABEL_KEY;

/**
 * Community Detection using Label Propagation implementation conforming to the Graphalytics benchmark.
 */
@PregelProcedure(name = "graphalytics.pregel.cdlp", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class LabelPropagationPregel implements BidirectionalPregelComputation<LabelPropagationPregelConfig> {

    public static final String LABEL = "label";

    @Override
    public PregelSchema schema(LabelPropagationPregelConfig config) {
        return PregelSchema.from(new Element(LABEL, ValueType.LONG));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(LABEL_KEY, ValueType.LONG),
                false,
                false
        );
    }

    @Override
    public void init(BidirectionalInitContext<LabelPropagationPregelConfig> context) {
        var labelProperty = context.config().initialLabelProperty();
        context.setNodeValue(LABEL, context.nodeProperties(labelProperty).longValue(context.nodeId()));
    }

    @Override
    public void compute(BidirectionalComputeContext<LabelPropagationPregelConfig> context, Messages messages) {
        if (context.isInitialSuperstep()) {
            context.sendToNeighbors(context.longNodeValue(LABEL));
            context.sendToIncomingNeighbors(context.longNodeValue(LABEL));
            return;
        }

        if (messages == null) {
            // No neighbours
            context.voteToHalt();
            return;
        }

        long oldValue = context.longNodeValue(LABEL);

        // Collect labels from incoming messages.
        long[] buffer = new long[context.degree() + context.incomingDegree()];
        int messageCount = 0;
        for (var message : messages) {
            buffer[messageCount++] = message.longValue();
        }

        // Sort the labels and determine the one with max frequency.
        int maxOccurences = 0;
        Arrays.sort(buffer, 0, messageCount);
        long newValue = buffer[0];
        int currentOccurences = 1;
        for (int i = 1; i < messageCount; i++) {
            if (buffer[i] == buffer[i - 1]) {
                currentOccurences++;

                if (currentOccurences > maxOccurences) {
                    maxOccurences = currentOccurences;
                    newValue = buffer[i];
                }
            } else {
                currentOccurences = 1;
            }
        }

        if (newValue != oldValue) {
            context.setNodeValue(LABEL, newValue);
        }

        context.sendToNeighbors(newValue);
        context.sendToIncomingNeighbors(newValue);
    }
}

