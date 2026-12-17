package io.avantgraph.graphalytics.neo4j.pregel;

import org.immutables.value.Value;
import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("LocalClusteringCoefficientPregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface LocalClusteringCoefficientPregelConfig extends PregelProcedureConfig {

    @Value.Default
    @Override
    default int maxIterations() {
        return 2;
    }

    static LocalClusteringCoefficientPregelConfig of(CypherMapWrapper userInput) {
        return new LocalClusteringCoefficientPregelConfigImpl(userInput);
    }
}
