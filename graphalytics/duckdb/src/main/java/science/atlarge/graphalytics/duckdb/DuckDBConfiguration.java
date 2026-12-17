package science.atlarge.graphalytics.duckdb;

import org.apache.commons.configuration.Configuration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.configuration.ConfigurationUtil;
import science.atlarge.graphalytics.configuration.GraphalyticsExecutionException;

/**
 * Collection of configurable platform options.
 */
public final class DuckDBConfiguration {

	protected static final Logger LOG = LogManager.getLogger();

	private static final String BENCHMARK_PROPERTIES_FILE = "benchmark.properties";
	private static final String USING_KEY_KEY = "platform.duckdb.using-key";
	private static final String MEMORY_LIMIT_KEY = "platform.duckdb.memory-limit";
	private static final String ALT_KEY = "platform.duckdb.alt";
	private static final String NUM_THREADS_KEY = "platform.duckdb.num-threads";

	private boolean usingKey = false;
	private String memoryLimit;
	private String alt;
	private Integer numThreads;

	public void setUsingKey(boolean usingKey) {
		this.usingKey = usingKey;
	}

	public boolean getUsingKey() {
		return usingKey;
	}

	public void setMemoryLimit(String l) {
		memoryLimit = l;
	}

	public String getMemoryLimit() {
		return memoryLimit;
	}

	public void setAlt(String a) {
		this.alt = a;
	}

	public String getAlt() {
		return alt;
	}

	public void setNumThreads(Integer numThreads) {
		this.numThreads = numThreads;
	}

	public Integer getNumThreads() {
		return numThreads;
	}

	/**
	 * Creates a new DuckDBConfiguration object to capture all platform parameters that are not specific to any algorithm.
	 */
	public DuckDBConfiguration(){
	}

	public static DuckDBConfiguration parsePropertiesFile() {

		DuckDBConfiguration platformConfig = new DuckDBConfiguration();

		Configuration configuration = null;
		try {
			configuration = ConfigurationUtil.loadConfiguration(BENCHMARK_PROPERTIES_FILE);
		} catch (Exception e) {
			LOG.warn(String.format("Failed to load configuration from %s", BENCHMARK_PROPERTIES_FILE));
			throw new GraphalyticsExecutionException("Failed to load configuration. Benchmark run aborted.", e);
		}

		Boolean usingKey = configuration.getBoolean(USING_KEY_KEY, null);
		if (usingKey != null) {
			platformConfig.setUsingKey(usingKey);
		}

		String memoryLimit = configuration.getString(MEMORY_LIMIT_KEY, null);
		if (memoryLimit != null && !memoryLimit.isEmpty()) {
			platformConfig.setMemoryLimit(memoryLimit);
		}

		String alt = configuration.getString(ALT_KEY, null);
		if (alt != null && !alt.isEmpty()) {
			platformConfig.setAlt(alt);
		}

		Integer numThreads = configuration.getInteger(NUM_THREADS_KEY, null);
		if (numThreads != null) {
			platformConfig.setNumThreads(numThreads);
		}

		return platformConfig;
	}

}
