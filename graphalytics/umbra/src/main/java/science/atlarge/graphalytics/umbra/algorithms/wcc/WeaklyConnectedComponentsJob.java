package science.atlarge.graphalytics.umbra.algorithms.wcc;

import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.umbra.UmbraConfiguration;
import science.atlarge.graphalytics.umbra.UmbraJob;
import science.atlarge.graphalytics.umbra.UmbraUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Weakly Connected Components job implementation for Umbra. This class is responsible for formatting WCC-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class WeaklyConnectedComponentsJob extends UmbraJob {

	/**
	 * Creates a new WeaklyConnectedComponentsJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputPath the path to the input graph.
	 */
	public WeaklyConnectedComponentsJob(RunSpecification runSpecification, UmbraConfiguration platformConfig,
										String inputPath, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputPath, outputPath, benchmarkGraph);
	}


	@Override
	public void execute() throws SQLException, ClassNotFoundException {
		Connection conn = UmbraUtil.getConnection(platformConfig);
		Statement statement = conn.createStatement();

		WeaklyConnectedComponentsComputation weaklyConnectedComponentsComputation = new WeaklyConnectedComponentsComputation(
				statement,
				platformConfig.getUsingKey(),
				getOutputPath());
		weaklyConnectedComponentsComputation.execute();
	}

}
