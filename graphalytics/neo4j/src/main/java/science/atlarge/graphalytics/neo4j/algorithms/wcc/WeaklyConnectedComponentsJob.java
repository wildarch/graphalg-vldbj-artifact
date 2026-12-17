package science.atlarge.graphalytics.neo4j.algorithms.wcc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.neo4j.driver.Session;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.neo4j.Neo4jConfiguration;
import science.atlarge.graphalytics.neo4j.Neo4jJob;
import science.atlarge.graphalytics.neo4j.ProcTimeLog;

/**
 * Weakly Connected Components job implementation for Neo4j. This class is responsible for formatting WCC-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class WeaklyConnectedComponentsJob extends Neo4jJob {
	private static final Logger LOG = LogManager.getLogger();

	/**
	 * Creates a new WeaklyConnectedComponents object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the path to the input graph.
	 */
	public WeaklyConnectedComponentsJob(RunSpecification runSpecification, Neo4jConfiguration platformConfig,
										String inputDir, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
	}

	@Override
	protected String execute(Session session) {
		if (benchmarkGraph.isDirected()) {
			session.run("CALL gds.graph.project('wcc-graph', {Vertex: {properties: 'vertexId'}}, 'EDGE')");
			ProcTimeLog.start();
			var results = session.run("""
				CALL graphalytics.pregel.wcc.write(
					'wcc-graph',
					{
						initialLabelProperty:'vertexId',
						maxIterations:10000}
					)
				""");
			// Ensure execution has completely finished by reading the result.
			var iters = results.single().get("ranIterations").asLong();
			ProcTimeLog.end();
			LOG.info("Ran for {} iterations", iters);
		} else {
			session.run("""
			CALL gds.graph.project(
				'wcc-graph',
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
			var results = session.run("""
				CALL graphalytics.pregel.wcc_undirected.write(
					'wcc-graph',
					{
						initialLabelProperty:'vertexId',
						maxIterations:10000}
					)
				""");
			// Ensure execution has completely finished by reading the result.
			var iters = results.single().get("ranIterations").asLong();
			ProcTimeLog.end();
			LOG.info("Ran for {} iterations", iters);
		}
		var result = session.run("""
                        WITH "MATCH (n) RETURN n.vertexId, n.LABEL" as query
                        CALL apoc.export.csv.query(query, "wcc-output.csv", {delim:' ', quotes:false})
                        YIELD file
                        RETURN file
                        """);
		session.run("CALL gds.graph.drop('wcc-graph')");
		return result.single().get("file").asString();
	}
}
