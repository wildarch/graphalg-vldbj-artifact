package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration("SingleSourceShortestPathPregelConfigImpl")
@SuppressWarnings("immutables:subtype")
public interface SingleSourceShortestPathPregelConfig extends PregelProcedureConfig {
    long startNode();

    static SingleSourceShortestPathPregelConfig of(CypherMapWrapper userInput) {
        return new SingleSourceShortestPathPregelConfigImpl(userInput);
    }
}
