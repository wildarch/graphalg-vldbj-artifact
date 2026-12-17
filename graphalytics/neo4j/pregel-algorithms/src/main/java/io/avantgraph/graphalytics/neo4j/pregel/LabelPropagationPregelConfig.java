package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.config.SeedConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("LabelPropagationPregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface LabelPropagationPregelConfig extends PregelProcedureConfig, SeedConfig {
    String initialLabelProperty();

    static LabelPropagationPregelConfig of(CypherMapWrapper userInput) {
        return new LabelPropagationPregelConfigImpl(userInput);
    }
}
