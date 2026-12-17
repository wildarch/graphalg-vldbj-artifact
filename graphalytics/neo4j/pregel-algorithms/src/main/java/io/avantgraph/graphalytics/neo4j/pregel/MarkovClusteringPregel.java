package io.avantgraph.graphalytics.neo4j.pregel;

import com.carrotsearch.hppc.LongDoubleHashMap;
import com.carrotsearch.hppc.cursors.LongDoubleCursor;
import org.neo4j.gds.api.nodeproperties.ValueType;
import org.neo4j.gds.beta.pregel.Element;
import org.neo4j.gds.beta.pregel.Messages;
import org.neo4j.gds.beta.pregel.Pregel;
import org.neo4j.gds.beta.pregel.PregelComputation;
import org.neo4j.gds.beta.pregel.PregelSchema;
import org.neo4j.gds.beta.pregel.annotation.GDSMode;
import org.neo4j.gds.beta.pregel.annotation.PregelProcedure;
import org.neo4j.gds.beta.pregel.context.ComputeContext;
import org.neo4j.gds.mem.MemoryEstimateDefinition;

import java.util.Arrays;
import java.util.Map;

/**
 * Markov Clustering (MCL).
 * <p>
 * The graph is interpreted as a matrix A where A[src, trg] is the number of
 * (parallel) relationships from src to trg. M0 is A with each column
 * normalized to sum to 1. Each iteration then computes
 * <pre>
 *   M' = normalizeColumns(square(M * M)), dropping entries <= pruneThreshold
 * </pre>
 * Node j stores column j of M: the row indices in {@link #SRC} and the
 * values in {@link #VAL}. After the final iteration, {@link #SRC} holds
 * original node ids.
 * <p>
 * Supersteps:
 * <ul>
 *   <li>0: every node i sends (i, 1) along each outgoing relationship.</li>
 *   <li>1: node j builds column j of M0 and sends (j, M[i,j]) to every i in
 *       its column, so that node i learns row i.</li>
 *   <li>2t (expand): node k receives row k and, for every M[k,j] in its row and
 *       M[i,k] in its column, sends (i, M[i,k] * M[k,j]) to j.</li>
 *   <li>2t+1 (inflate, prune): node j sums the received products into column j
 *       of M * M, squares and normalizes it, prunes it, and sends out its
 *       row entries again (unless this was the last iteration).</li>
 * </ul>
 * Pregel messages are single doubles, so a (node id, value) pair is packed
 * into one double by storing the node id in the low mantissa bits of the
 * value. With n nodes this costs ceil(log2(n)) bits of value precision.
 */
@PregelProcedure(name = "graphalytics.pregel.mcl", modes = {GDSMode.STREAM, GDSMode.WRITE})
public class MarkovClusteringPregel implements PregelComputation<MarkovClusteringPregelConfig> {

    public static final String SRC = "src";
    public static final String VAL = "val";

    /** Keep at least this many bits of mantissa for the packed values. */
    private static final int MIN_VALUE_BITS = 30;

    @Override
    public PregelSchema schema(MarkovClusteringPregelConfig config) {
        return PregelSchema.from(
                new Element(SRC, ValueType.LONG_ARRAY),
                new Element(VAL, ValueType.DOUBLE_ARRAY));
    }

    @Override
    public MemoryEstimateDefinition estimateDefinition(boolean isAsynchronous) {
        return () -> Pregel.memoryEstimation(
                Map.of(SRC, ValueType.LONG_ARRAY, VAL, ValueType.DOUBLE_ARRAY),
                false,
                false
        );
    }

    @Override
    public void compute(ComputeContext<MarkovClusteringPregelConfig> context, Messages messages) {
        var codec = new Codec(context.nodeCount());
        int superstep = context.superstep();
        int iteration = superstep / 2;
        boolean isLast = iteration == context.config().iterations();

        if (superstep == 0) {
            context.sendToNeighbors(codec.encode(context.nodeId(), 1.0));
        } else if (superstep == 1) {
            // Build column j of M0 from the incoming relationship counts.
            var counts = sumMessages(codec, messages);
            double sum = 0;
            for (LongDoubleCursor c : counts) {
                sum += c.value;
            }

            var src = new long[counts.size()];
            var val = new double[counts.size()];
            int n = 0;
            for (LongDoubleCursor c : counts) {
                src[n] = c.key;
                val[n] = c.value / sum;
                n++;
            }
            storeColumn(context, codec, src, val, n, isLast);
        } else if (superstep % 2 == 0) {
            // Expand: combine row k (from messages) with column k.
            var src = context.longArrayNodeValue(SRC);
            var val = context.doubleArrayNodeValue(VAL);
            var it = messages.doubleIterator();
            while (it.hasNext()) {
                double msg = it.nextDouble();
                long trg = codec.id(msg);
                double rowVal = codec.value(msg);
                for (int i = 0; i < src.length; i++) {
                    context.sendTo(trg, codec.encode(src[i], val[i] * rowVal));
                }
            }
        } else {
            // Column j of M * M, then inflate and prune.
            var expand = sumMessages(codec, messages);
            double sum = 0;
            for (LongDoubleCursor c : expand) {
                sum += c.value * c.value;
            }

            double threshold = context.config().pruneThreshold();
            var src = new long[expand.size()];
            var val = new double[expand.size()];
            int n = 0;
            for (LongDoubleCursor c : expand) {
                double v = (c.value * c.value) / sum;
                if (v > threshold) {
                    src[n] = c.key;
                    val[n] = v;
                    n++;
                }
            }
            storeColumn(context, codec, src, val, n, isLast);
        }
    }

    private static LongDoubleHashMap sumMessages(Codec codec, Messages messages) {
        var sums = new LongDoubleHashMap();
        var it = messages.doubleIterator();
        while (it.hasNext()) {
            double msg = it.nextDouble();
            sums.addTo(codec.id(msg), codec.value(msg));
        }
        return sums;
    }

    /**
     * Stores the first n entries as this node's column. Unless this is the
     * last iteration, every row index i is sent (j, M[i,j]) so that it can
     * reconstruct its row for the next expand step.
     */
    private static void storeColumn(
            ComputeContext<MarkovClusteringPregelConfig> context,
            Codec codec,
            long[] src,
            double[] val,
            int n,
            boolean isLast
    ) {
        if (n != src.length) {
            src = Arrays.copyOf(src, n);
            val = Arrays.copyOf(val, n);
        }

        if (isLast) {
            for (int i = 0; i < n; i++) {
                src[i] = context.toOriginalId(src[i]);
            }
            context.setNodeValue(SRC, src);
            context.setNodeValue(VAL, val);
            context.voteToHalt();
            return;
        }

        context.setNodeValue(SRC, src);
        context.setNodeValue(VAL, val);
        long self = context.nodeId();
        for (int i = 0; i < n; i++) {
            context.sendTo(src[i], codec.encode(self, val[i]));
        }
    }

    /**
     * Packs a node id and a non-negative finite value into one double by
     * replacing the lowest mantissa bits of the value with the id. The value
     * is rounded to the remaining precision.
     */
    static final class Codec {
        private final int idBits;
        private final long idMask;

        Codec(long nodeCount) {
            this.idBits = Math.max(1, 64 - Long.numberOfLeadingZeros(nodeCount - 1));
            if (52 - idBits < MIN_VALUE_BITS) {
                throw new IllegalArgumentException(
                        "Too many nodes to pack node ids into messages: " + nodeCount);
            }
            this.idMask = (1L << idBits) - 1;
        }

        double encode(long id, double value) {
            long bits = Double.doubleToRawLongBits(value);
            bits = (bits + (1L << (idBits - 1))) & ~idMask;
            return Double.longBitsToDouble(bits | id);
        }

        long id(double message) {
            return Double.doubleToRawLongBits(message) & idMask;
        }

        double value(double message) {
            return Double.longBitsToDouble(Double.doubleToRawLongBits(message) & ~idMask);
        }
    }
}
