package science.atlarge.graphalytics.neo4j.algorithms.cdlp;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.neo4j.driver.Session;
import science.atlarge.graphalytics.domain.algorithms.CommunityDetectionLPParameters;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.neo4j.Neo4jConfiguration;
import science.atlarge.graphalytics.neo4j.Neo4jJob;
import science.atlarge.graphalytics.neo4j.ProcTimeLog;

/**
 * Community Detection by job implementation for Neo4j. This class is responsible for formatting CDLP-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class CommunityDetectionLPJob extends Neo4jJob {
	private static final Logger LOG = LogManager.getLogger();

	/**
	 * Creates a new LocalClusteringCoefficientJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the path to the input graph.
	 */
	public CommunityDetectionLPJob(RunSpecification runSpecification, Neo4jConfiguration platformConfig,
                                   String inputDir, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
	}

	@Override
	protected String execute(Session session) {
		var params = (CommunityDetectionLPParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();

		if (benchmarkGraph.isDirected()) {
			session.run("CALL gds.graph.project('cdlp-graph', {Vertex: {properties: 'vertexId'}}, 'EDGE')");
			ProcTimeLog.start();
			session.run(String.format("""
				CALL graphalytics.pregel.cdlp.write(
					'cdlp-graph',
					{
						initialLabelProperty:'vertexId',
						maxIterations:%d}
					)
				""", params.getMaxIterations()+1));
			ProcTimeLog.end();
		} else {
			session.run("""
			CALL gds.graph.project(
				'cdlp-graph',
				{
					Vertex: {
						properties: 'vertexId'
					}
				},
				{
					EDGE: { orientation: 'UNDIRECTED' }
				})
					""");
			ProcTimeLog.start();
			var results = session.run(String.format("""
				CALL graphalytics.pregel.cdlp_undirected.write(
					'cdlp-graph',
					{
						initialLabelProperty:'vertexId',
						maxIterations:%d}
					)
				""", params.getMaxIterations()+1));
			// Ensure execution has completely finished by reading the result.
			var iters = results.single().get("ranIterations").asLong();
			ProcTimeLog.end();
			LOG.info("Ran for {} iterations", iters);
		}
		var result = session.run("""
                        WITH "MATCH (n) RETURN n.vertexId, n.label" as query
                        CALL apoc.export.csv.query(query, "cdlp-output.csv", {delim:' ', quotes:false})
                        YIELD file
                        RETURN file
                        """);
		session.run("CALL gds.graph.drop('cdlp-graph')");
		return result.single().get("file").asString();
	}
}
