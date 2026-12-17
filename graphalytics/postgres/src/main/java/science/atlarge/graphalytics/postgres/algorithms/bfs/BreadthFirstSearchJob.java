package science.atlarge.graphalytics.postgres.algorithms.bfs;

import science.atlarge.graphalytics.domain.algorithms.BreadthFirstSearchParameters;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.postgres.PostgresConfiguration;
import science.atlarge.graphalytics.postgres.PostgresJob;
import science.atlarge.graphalytics.postgres.PostgresUtil;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Breadth First Search job implementation for Postgres. This class is responsible for formatting BFS-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class BreadthFirstSearchJob extends PostgresJob {

	/**
	 * Creates a new BreadthFirstSearchJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputPath the path to the input graph.
	 */
	public BreadthFirstSearchJob(RunSpecification runSpecification, PostgresConfiguration platformConfig,
                                 String inputPath, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputPath, outputPath, benchmarkGraph);
	}


	@Override
	public void execute() throws SQLException, ClassNotFoundException, IOException {
		BreadthFirstSearchParameters params = (BreadthFirstSearchParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();
		long sourceVertex = params.getSourceVertex();

		Connection conn = PostgresUtil.getConnection(platformConfig);
		Statement statement = conn.createStatement();

		BreadthFirstSearchComputation breadthFirstSearchComputation = new BreadthFirstSearchComputation(statement, getOutputPath(), sourceVertex);
		breadthFirstSearchComputation.execute();
	}

}
