package science.atlarge.graphalytics.flowlog;

import org.apache.commons.configuration.Configuration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.configuration.ConfigurationUtil;
import science.atlarge.graphalytics.configuration.GraphalyticsExecutionException;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Collection of configurable platform options.
 */
public final class FlowlogConfiguration {

	protected static final Logger LOG = LogManager.getLogger();

	private static final String BENCHMARK_PROPERTIES_FILE = "benchmark.properties";
	private static final String COMPILER_KEY = "platform.flowlog.compiler";
	private static final String NUM_THREADS_KEY = "platform.flowlog.num-threads";
	private static final String COMPILE_CACHE_KEY = "platform.flowlog.compile-cache";

	private Path compilerPath;
	private int numThreads;
	private Path algorithmsDirectory;
	private Path compileCacheDirectory;

	/**
	 * Creates a new FlowLogConfiguration object to capture all platform parameters that are not specific to any
	 * algorithm.
	 */
	public FlowlogConfiguration(){
	}

	public void setCompilerPath(Path compilerPath) {
		this.compilerPath = compilerPath;
	}

	public Path getCompilerPath() {
		return compilerPath;
	}

	public void setNumThreads(int numThreads) {
		this.numThreads = numThreads;
	}

	public int getNumThreads() {
		return numThreads;
	}

	public void setAlgorithmsDirectory(Path algorithmsDirectory) {
		this.algorithmsDirectory = algorithmsDirectory;
	}

	public Path getAlgorithmsDirectory() {
		return this.algorithmsDirectory;
	}

	public void setCompileCacheDirectory(Path compileCacheDirectory) {
		this.compileCacheDirectory = compileCacheDirectory;
	}

	public Path getCompileCacheDirectory() {
		return this.compileCacheDirectory;
	}

	public static FlowlogConfiguration parsePropertiesFile() {
		FlowlogConfiguration platformConfig = new FlowlogConfiguration();

		Configuration configuration = null;
		try {
			configuration = ConfigurationUtil.loadConfiguration(BENCHMARK_PROPERTIES_FILE);
		} catch (Exception e) {
			LOG.warn(String.format("Failed to load configuration from %s", BENCHMARK_PROPERTIES_FILE));
			throw new GraphalyticsExecutionException("Failed to load configuration. Benchmark run aborted.", e);
		}

		Path algorithmsDirectory = Paths.get("./bin/algorithms");
		platformConfig.setAlgorithmsDirectory(algorithmsDirectory);

		Integer numThreads = configuration.getInteger(NUM_THREADS_KEY, null);
		if (numThreads == null) {
			throw new GraphalyticsExecutionException("Configuration must set platform.flowlog.num-threads");
		}

		platformConfig.setNumThreads(numThreads);

		String compiler = configuration.getString(COMPILER_KEY, "flowlog-compiler");
		platformConfig.setCompilerPath(Paths.get(compiler));

		String compileCacheDirectory = configuration.getString(COMPILE_CACHE_KEY, "/tmp");
		platformConfig.setCompileCacheDirectory(Paths.get(compileCacheDirectory));

		return platformConfig;
	}

}
