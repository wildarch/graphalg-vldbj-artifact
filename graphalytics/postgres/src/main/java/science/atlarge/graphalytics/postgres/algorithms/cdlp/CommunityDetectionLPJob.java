package science.atlarge.graphalytics.postgres.algorithms.cdlp;

import science.atlarge.graphalytics.domain.algorithms.CommunityDetectionLPParameters;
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
 * Community Detection by job implementation for Postgres. This class is responsible for formatting CDLP-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class CommunityDetectionLPJob extends PostgresJob {

	/**
	 * Creates a new LocalClusteringCoefficientJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputPath the path to the input graph.
	 */
	public CommunityDetectionLPJob(RunSpecification runSpecification, PostgresConfiguration platformConfig,
                                   String inputPath, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputPath, outputPath, benchmarkGraph);
	}

	@Override
	public void execute() throws SQLException, ClassNotFoundException, IOException {
		Connection conn = PostgresUtil.getConnection(platformConfig);
		Statement statement = conn.createStatement();

		CommunityDetectionLPParameters params = (CommunityDetectionLPParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();

		CommunityDetectionLPComputation communityDetectionLPComputation = new CommunityDetectionLPComputation(statement, getOutputPath(), params.getMaxIterations());
		communityDetectionLPComputation.execute();
	}

}
