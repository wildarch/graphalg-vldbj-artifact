package science.atlarge.graphalytics.postgres;

import org.apache.commons.configuration.Configuration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.configuration.ConfigurationUtil;
import science.atlarge.graphalytics.configuration.GraphalyticsExecutionException;

import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;

/**
 * Collection of configurable platform options.
 */
public final class PostgresConfiguration {

	protected static final Logger LOG = LogManager.getLogger();

	private static final String BENCHMARK_PROPERTIES_FILE = "benchmark.properties";
	private static final String SERVER_PORT_KEY = "platform.postgres.server-port";

	private int serverPort = 5432;

	/**
	 * Creates a new PostgresConfiguration object to capture all platform parameters that are not specific to any algorithm.
	 */
	public PostgresConfiguration(){
	}

	/**
	 * @param numThreads the number of threads to use on each machine
	 */
	public void setServerPort(int p) {
		this.serverPort = p;
	}

	/**
	 * @return the number of threads to use on each machine
	 */
	public int getServerPort() {
		return serverPort;
	}


	public static PostgresConfiguration parsePropertiesFile() {

		PostgresConfiguration platformConfig = new PostgresConfiguration();

		Configuration configuration = null;
		try {
			configuration = ConfigurationUtil.loadConfiguration(BENCHMARK_PROPERTIES_FILE);
		} catch (Exception e) {
			LOG.warn(String.format("Failed to load configuration from %s", BENCHMARK_PROPERTIES_FILE));
			throw new GraphalyticsExecutionException("Failed to load configuration. Benchmark run aborted.", e);
		}

		Integer serverPort = configuration.getInteger(SERVER_PORT_KEY, null);
		if (serverPort != null) {
			platformConfig.setServerPort(serverPort);
		}

		return platformConfig;
	}

}
