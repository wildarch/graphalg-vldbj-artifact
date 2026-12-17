package science.atlarge.graphalytics.umbra;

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
public final class UmbraConfiguration {

	protected static final Logger LOG = LogManager.getLogger();

	private static final String BENCHMARK_PROPERTIES_FILE = "benchmark.properties";
	private static final String SERVER_PORT_KEY = "platform.umbra.server-port";
	private static final String NUM_THREADS_KEY = "platform.umbra.num-threads";
	private static final String USING_KEY_KEY = "platform.umbra.using-key";

	private long serverPort = 5432;
	private boolean usingKey = false;

	/**
	 * Creates a new UmbraConfiguration object to capture all platform parameters that are not specific to any algorithm.
	 */
	public UmbraConfiguration(){
	}

	public void setServerPort(long p) { serverPort = p; }
	public long getServerPort() { return serverPort; }

	public void setUsingKey(boolean usingKey) {
		this.usingKey = usingKey;
	}

	public boolean getUsingKey() { return usingKey; }

	public static UmbraConfiguration parsePropertiesFile() {

		UmbraConfiguration platformConfig = new UmbraConfiguration();

		Configuration configuration = null;
		try {
			configuration = ConfigurationUtil.loadConfiguration(BENCHMARK_PROPERTIES_FILE);
		} catch (Exception e) {
			LOG.warn(String.format("Failed to load configuration from %s", BENCHMARK_PROPERTIES_FILE));
			throw new GraphalyticsExecutionException("Failed to load configuration. Benchmark run aborted.", e);
		}

		long serverPort = configuration.getLong(SERVER_PORT_KEY, 5432);
		platformConfig.setServerPort(serverPort);

		Boolean usingKey = configuration.getBoolean(USING_KEY_KEY, null);
		if (usingKey != null) {
			platformConfig.setUsingKey(usingKey);
		}

		return platformConfig;
	}

}
