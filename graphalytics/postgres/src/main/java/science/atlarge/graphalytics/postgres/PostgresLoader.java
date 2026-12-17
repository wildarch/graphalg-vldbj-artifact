package science.atlarge.graphalytics.postgres;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.domain.graph.FormattedGraph;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;


/**
 * Base class for graph loading in the platform driver.
 */
public class PostgresLoader {

	private static final Logger LOG = LogManager.getLogger();

	protected FormattedGraph formattedGraph;
	protected PostgresConfiguration platformConfig;
	protected PostgresLoadComputation postgresLoadComputation;

	/**
	 * Graph loader for Postgres.
	 * @param formattedGraph
	 * @param platformConfig
	 */
	public PostgresLoader(FormattedGraph formattedGraph, PostgresConfiguration platformConfig) throws SQLException, ClassNotFoundException {
		this.formattedGraph = formattedGraph;
		this.platformConfig = platformConfig;
		Connection conn = PostgresUtil.getConnection(platformConfig);
		Statement statement = conn.createStatement();

		postgresLoadComputation = new PostgresLoadComputation(statement,
				formattedGraph.getVertexFilePath(),
				formattedGraph.getEdgeFilePath(),
				formattedGraph.isDirected(),
				formattedGraph.hasEdgeProperties());
	}

	public void load() throws Exception {
		postgresLoadComputation.load();
	}

	public void unload() throws Exception {
		postgresLoadComputation.unload();
	}

}
