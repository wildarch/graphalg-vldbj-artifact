package science.atlarge.graphalytics.postgres.algorithms.lcc;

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
 * Local Clustering Coefficient job implementation for Postgres. This class is responsible for formatting LCC-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class LocalClusteringCoefficientJob extends PostgresJob {

	/**
	 * Creates a new LocalClusteringCoefficientJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputPath th path to the input graph.
	 */
	public LocalClusteringCoefficientJob(RunSpecification runSpecification, PostgresConfiguration platformConfig,
										 String inputPath, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputPath, outputPath, benchmarkGraph);
	}

	@Override
	public void execute() throws SQLException, ClassNotFoundException, IOException {
		Connection conn = PostgresUtil.getConnection(platformConfig);
		Statement statement = conn.createStatement();

		LocalClusteringCoefficientComputation localClusteringCoefficientComputation = new LocalClusteringCoefficientComputation(statement, getOutputPath());
		localClusteringCoefficientComputation.execute();
	}

}
