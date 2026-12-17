package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("WeaklyConnectedComponentsPregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface WeaklyConnectedComponentsPregelConfig extends PregelProcedureConfig {
    String initialLabelProperty();
    static WeaklyConnectedComponentsPregelConfig of(CypherMapWrapper userInput) {
        return new WeaklyConnectedComponentsPregelConfigImpl(userInput);
    }
}
