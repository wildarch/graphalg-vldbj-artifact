package science.atlarge.graphalytics.postgres.algorithms.wcc;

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
 * Weakly Connected Components job implementation for Postgres. This class is responsible for formatting WCC-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class WeaklyConnectedComponentsJob extends PostgresJob {

	/**
	 * Creates a new WeaklyConnectedComponentsJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputPath the path to the input graph.
	 */
	public WeaklyConnectedComponentsJob(RunSpecification runSpecification, PostgresConfiguration platformConfig,
										String inputPath, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputPath, outputPath, benchmarkGraph);
	}


	@Override
	public void execute() throws SQLException, ClassNotFoundException, IOException {
		Connection conn = PostgresUtil.getConnection(platformConfig);
		Statement statement = conn.createStatement();

		WeaklyConnectedComponentsComputation weaklyConnectedComponentsComputation = new WeaklyConnectedComponentsComputation(statement, getOutputPath());
		weaklyConnectedComponentsComputation.execute();
	}

}
