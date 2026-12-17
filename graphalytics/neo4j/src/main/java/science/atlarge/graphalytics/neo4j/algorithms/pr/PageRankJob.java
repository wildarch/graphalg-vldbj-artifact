package science.atlarge.graphalytics.neo4j.algorithms.pr;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.neo4j.driver.Session;
import science.atlarge.graphalytics.domain.algorithms.PageRankParameters;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.neo4j.Neo4jConfiguration;
import science.atlarge.graphalytics.neo4j.Neo4jJob;
import science.atlarge.graphalytics.neo4j.ProcTimeLog;

/**
 * PageRank job implementation for Neo4j. This class is responsible for formatting PR-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class PageRankJob extends Neo4jJob {
    private static final Logger LOG = LogManager.getLogger();

    /**
     * Creates a new PageRankJob object with all mandatory parameters specified.
     *
     * @param platformConfig the platform configuration.
     * @param inputDir      the path to the input graph.
     */
    public PageRankJob(RunSpecification runSpecification, Neo4jConfiguration platformConfig,
                       String inputDir, String outputPath, Graph benchmarkGraph) {
        super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
    }

    @Override
    protected String execute(Session session) {
        var params = (PageRankParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();
        if (benchmarkGraph.isDirected()) {
            session.run("CALL gds.graph.project('pr-graph', 'Vertex', 'EDGE')");
        } else {
            session.run("""
			CALL gds.graph.project(
				'pr-graph',
				'Vertex',
				{
					EDGE: { orientation: 'UNDIRECTED' }
				})
					""");
        }
        ProcTimeLog.start();
        var results = session.run(String.format(
                "CALL graphalytics.pregel.pr.write('pr-graph', { maxIterations:%d, dampingFactor:%f }) ",
                params.getNumberOfIterations()+1,
                params.getDampingFactor()));
        // Ensure execution has completely finished by reading the result.
        var iters = results.single().get("ranIterations").asLong();
        ProcTimeLog.end();
        LOG.info("Ran for {} iterations", iters);
        var result = session.run("""
                        WITH "MATCH (n) RETURN n.vertexId, n.pagerank" as query
                        CALL apoc.export.csv.query(query, "pr-output.csv", {delim:' ', quotes:false})
                        YIELD file
                        RETURN file
                        """);
        session.run("CALL gds.graph.drop('pr-graph')");
        return result.single().get("file").asString();
    }
}
