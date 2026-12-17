package io.avantgraph.graphalytics.neo4j.pregel;

import org.immutables.value.Value;
import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("MarkovClusteringPregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface MarkovClusteringPregelConfig extends PregelProcedureConfig {

    /**
     * Number of expand / inflate / prune iterations.
     */
    @Value.Default
    @Configuration.IntegerRange(min = 0)
    default int iterations() {
        return 20;
    }

    /**
     * Entries with a (normalized) value at or below this threshold are pruned.
     */
    @Value.Default
    default double pruneThreshold() {
        return 0.00001;
    }

    /**
     * Each MCL iteration takes two supersteps, plus two supersteps to build
     * the initial matrix. The default fits the default 20 iterations.
     */
    @Value.Default
    @Override
    default int maxIterations() {
        return 2 * 20 + 2;
    }

    @Configuration.Check
    default void validateMaxIterations() {
        if (maxIterations() < 2 * iterations() + 2) {
            throw new IllegalArgumentException(
                    "maxIterations must be at least 2 * iterations + 2 = " + (2 * iterations() + 2));
        }
    }

    static MarkovClusteringPregelConfig of(CypherMapWrapper userInput) {
        return new MarkovClusteringPregelConfigImpl(userInput);
    }
}
