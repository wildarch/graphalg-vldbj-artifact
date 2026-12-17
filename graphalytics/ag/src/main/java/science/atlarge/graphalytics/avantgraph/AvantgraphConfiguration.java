package science.atlarge.graphalytics.avantgraph;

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
public final class AvantgraphConfiguration {

	protected static final Logger LOG = LogManager.getLogger();

	private static final String BENCHMARK_PROPERTIES_FILE = "benchmark.properties";
	private static final String SCHEMA_PATH_KEY = "platform.avantgraph.ag-schema";
	private static final String LOADER_PATH_KEY = "platform.avantgraph.ag-load-graph";
	private static final String CSR_PATH_KEY = "platform.avantgraph.ag-csr";
	private static final String AVANTGRAPH_PATH_KEY = "platform.avantgraph.avantgraph";
	private static final String ALGORITHMS_DIRECTORY_KEY = "platform.avantgraph.algorithms-directory";

	private Path schemaPath;
	private Path loaderPath;
	private Path csrPath;
	private Path avantgraphPath;
	private Path algorithmsDirectory;

	/**
	 * Creates a new AvantGraphConfiguration object to capture all platform parameters that are not specific to any
	 * algorithm.
	 */
	public AvantgraphConfiguration(){
	}

	public Path getSchemaPath() {
		return schemaPath;
	}

	private void setSchemaPath(Path schemaPath) {
		this.schemaPath = schemaPath;
	}

	public Path getLoaderPath() {
		return loaderPath;
	}

	private void setLoaderPath(Path loaderPath) {
		this.loaderPath = loaderPath;
	}

	public Path getCSRPath() {
		return csrPath;
	}

	private void setCSRPath(Path path) {
		this.csrPath = path;
	}

	public Path getAvantgraphPath() {
		return avantgraphPath;
	}

	private void setAvantgraphPath(Path path) {
		this.avantgraphPath = path;
	}

	public Path getAlgorithmsDirectory() {
		return algorithmsDirectory;
	}

	private void setAlgorithmsDirectory(Path path) {
		this.algorithmsDirectory = path;
	}

	public static AvantgraphConfiguration parsePropertiesFile() {

		AvantgraphConfiguration platformConfig = new AvantgraphConfiguration();

		Configuration configuration = null;
		try {
			configuration = ConfigurationUtil.loadConfiguration(BENCHMARK_PROPERTIES_FILE);
		} catch (Exception e) {
			LOG.warn(String.format("Failed to load configuration from %s", BENCHMARK_PROPERTIES_FILE));
			throw new GraphalyticsExecutionException("Failed to load configuration. Benchmark run aborted.", e);
		}

		String schemaPath = configuration.getString(SCHEMA_PATH_KEY, "ag-schema");
		platformConfig.setSchemaPath(Paths.get(schemaPath));

		String loaderPath = configuration.getString(LOADER_PATH_KEY, "ag-load-graph");
		platformConfig.setLoaderPath(Paths.get(loaderPath));

		String csrPath = configuration.getString(CSR_PATH_KEY, "ag-csr");
		platformConfig.setCSRPath(Paths.get(csrPath));

		String avantgraphPath = configuration.getString(AVANTGRAPH_PATH_KEY, "avantgraph");
		platformConfig.setAvantgraphPath(Paths.get(avantgraphPath));

		String algorithmsDirectory = configuration.getString(ALGORITHMS_DIRECTORY_KEY, "bin/algorithms");
		platformConfig.setAlgorithmsDirectory(Paths.get(algorithmsDirectory));

		return platformConfig;
	}
}
