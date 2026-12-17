package science.atlarge.graphalytics.postgres.algorithms.pr;

import science.atlarge.graphalytics.domain.algorithms.PageRankParameters;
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
 * PageRank job implementation for Postgres. This class is responsible for formatting PR-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class PageRankJob extends PostgresJob {

    /**
     * Creates a new PageRankJob object with all mandatory parameters specified.
     *
     * @param platformConfig the platform configuration.
     * @param inputPath      the path to the input graph.
     */
    public PageRankJob(RunSpecification runSpecification, PostgresConfiguration platformConfig,
                       String inputPath, String outputPath, Graph benchmarkGraph) {
        super(runSpecification, platformConfig, inputPath, outputPath, benchmarkGraph);
    }

    @Override
    public void execute() throws SQLException, IOException, ClassNotFoundException {
        PageRankParameters params = (PageRankParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();

        Connection conn = PostgresUtil.getConnection(platformConfig);
        Statement statement = conn.createStatement();

PageRankComputation pageRankComputation = new PageRankComputation(statement, getOutputPath(), params.getNumberOfIterations(), params.getDampingFactor());
		pageRankComputation.execute();
	}

}
