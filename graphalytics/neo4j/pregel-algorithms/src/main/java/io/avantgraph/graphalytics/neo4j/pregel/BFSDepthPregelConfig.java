package io.avantgraph.graphalytics.neo4j.pregel;

import org.neo4j.gds.annotation.Configuration;
import org.neo4j.gds.annotation.ValueClass;
import org.neo4j.gds.beta.pregel.PregelProcedureConfig;
import org.neo4j.gds.core.CypherMapWrapper;

@ValueClass
@Configuration
@SuppressWarnings("immutables:subtype")
public interface BFSDepthPregelConfig extends PregelProcedureConfig {
    long startNode();

    static BFSDepthPregelConfig of(CypherMapWrapper userInput) {
        return new BFSDepthPregelConfigImpl(userInput);
    }
}