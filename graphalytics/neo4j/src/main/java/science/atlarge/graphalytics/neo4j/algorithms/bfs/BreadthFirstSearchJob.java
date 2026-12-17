package science.atlarge.graphalytics.neo4j.algorithms.bfs;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.neo4j.driver.Session;
import science.atlarge.graphalytics.neo4j.Neo4jConfiguration;
import science.atlarge.graphalytics.domain.algorithms.BreadthFirstSearchParameters;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.neo4j.Neo4jJob;
import science.atlarge.graphalytics.neo4j.ProcTimeLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Breadth First Search job implementation for Neo4j. This class is responsible for formatting BFS-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class BreadthFirstSearchJob extends Neo4jJob {
	private static final Logger LOG = LogManager.getLogger();

	/**
	 * Creates a new BreadthFirstSearchJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the path to the input graph.
	 */
	public BreadthFirstSearchJob(RunSpecification runSpecification, Neo4jConfiguration platformConfig,
                                 String inputDir, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
	}

	@Override
	protected String execute(Session session) {
		var params = (BreadthFirstSearchParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();
		if (benchmarkGraph.isDirected()) {
			session.run("CALL gds.graph.project('bfs-graph', 'Vertex', 'EDGE')");
		} else {
			session.run("""
			CALL gds.graph.project(
				'bfs-graph',
				'Vertex',
				{
					EDGE: { orientation: 'UNDIRECTED' }
				})
					""");
		}
		ProcTimeLog.start();
		var results = session.run(String.format("""
            MATCH (n:Vertex{vertexId:%d})
            CALL graphalytics.pregel.bfs.write('bfs-graph', { startNode: ID(n), maxIterations:10000})
            YIELD ranIterations
            RETURN ranIterations
            """, params.getSourceVertex()));
		// Ensure execution has completely finished by reading the result.
		var iters = results.single().get("ranIterations").asLong();
		ProcTimeLog.end();
		LOG.info("Ran for {} iterations", iters);
		var result = session.run("""
                        WITH "MATCH (n) RETURN n.vertexId, n.DEPTH" as query
                        CALL apoc.export.csv.query(query, "bfs-output.csv", {delim:' ', quotes:false})
                        YIELD file
                        RETURN file
                        """);
		session.run("CALL gds.graph.drop('bfs-graph')");
		return result.single().get("file").asString();
	}
}
