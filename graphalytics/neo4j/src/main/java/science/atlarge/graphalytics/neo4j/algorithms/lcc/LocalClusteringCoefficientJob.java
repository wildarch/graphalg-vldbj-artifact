package science.atlarge.graphalytics.neo4j.algorithms.lcc;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.neo4j.driver.Result;
import org.neo4j.driver.Session;
import science.atlarge.graphalytics.domain.algorithms.BreadthFirstSearchParameters;
import science.atlarge.graphalytics.neo4j.Neo4jConfiguration;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.neo4j.Neo4jJob;
import science.atlarge.graphalytics.neo4j.ProcTimeLog;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Local Clustering Coefficient job implementation for Neo4j. This class is responsible for formatting LCC-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class LocalClusteringCoefficientJob extends Neo4jJob {
	private static final Logger LOG = LogManager.getLogger();

	/**
	 * Creates a new LocalClusteringCoefficientJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the path to the input graph.
	 */
	public LocalClusteringCoefficientJob(RunSpecification runSpecification, Neo4jConfiguration platformConfig,
										 String inputDir, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
	}

	@Override
	protected String execute(Session session) {
		if (benchmarkGraph.isDirected()) {
			session.run("CALL gds.graph.project('lcc-graph', 'Vertex', 'EDGE')");
		} else {
			session.run("""
			CALL gds.graph.project(
				'lcc-graph',
				'Vertex',
				{
					EDGE: { orientation: 'UNDIRECTED' }
				})
					""");
		}
		ProcTimeLog.start();
		Result results;
		if (benchmarkGraph.isDirected()) {
			results = session.run("CALL graphalytics.pregel.lcc.write('lcc-graph', {maxIterations:1})");
		} else {
			results = session.run("CALL graphalytics.pregel.lcc_undirected.write('lcc-graph', {maxIterations:1})");
		}
		// Ensure execution has completely finished by reading the result.
		var iters = results.single().get("ranIterations").asLong();
		ProcTimeLog.end();
		LOG.info("Ran for {} iterations", iters);
		var result = session.run("""
                        WITH "MATCH (n) RETURN n.vertexId, n.LCC" as query
                        CALL apoc.export.csv.query(query, "lcc-output.csv", {delim:' ', quotes:false})
                        YIELD file
                        RETURN file
                        """);
		session.run("CALL gds.graph.drop('lcc-graph')");
		return result.single().get("file").asString();
	}
}
