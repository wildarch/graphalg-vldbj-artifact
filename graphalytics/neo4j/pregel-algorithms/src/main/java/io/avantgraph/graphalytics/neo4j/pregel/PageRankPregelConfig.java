package io.avantgraph.graphalytics.neo4j.pregel;

import org.immutables.value.Value;
import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.config.SeedConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("PageRankPregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface PageRankPregelConfig extends PregelProcedureConfig, SeedConfig {
    @Value.Default
    default double dampingFactor() {
        return 0.85;
    }

    static PageRankPregelConfig of(CypherMapWrapper userInput) {
        return new PageRankPregelConfigImpl(userInput);
    }
}
