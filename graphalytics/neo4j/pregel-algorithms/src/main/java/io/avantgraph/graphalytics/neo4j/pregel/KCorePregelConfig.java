package io.avantgraph.graphalytics.neo4j.pregel;

import org.immutables.value.Value;
import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("KCorePregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface KCorePregelConfig extends PregelProcedureConfig {

    /**
     * Minimum number of outgoing relationships to other core nodes that every
     * node in the core must have.
     */
    @Configuration.IntegerRange(min = 0)
    int k();

    /**
     * Peeling takes one superstep per round of removed nodes, which can be
     * many more than the GDS default. Do not go overboard though: GDS creates
     * a progress task for every potential iteration up front.
     */
    @Value.Default
    @Override
    default int maxIterations() {
        return 10_000;
    }

    static KCorePregelConfig of(CypherMapWrapper userInput) {
        return new KCorePregelConfigImpl(userInput);
    }
}
