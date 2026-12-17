package science.atlarge.graphalytics.flowlog.algorithms.sssp;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.configuration.GraphalyticsExecutionException;
import science.atlarge.graphalytics.domain.algorithms.SingleSourceShortestPathsParameters;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.flowlog.FlowlogConfiguration;
import science.atlarge.graphalytics.flowlog.FlowlogJob;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Single Source Shortest Paths job implementation for FlowLog. This class is responsible for formatting
 * SSSP-specific arguments to be passed to the platform executable, and does not include the implementation of the
 * algorithm.
 */
public final class SingleSourceShortestPathsJob extends FlowlogJob {
	private static final Logger LOG = LogManager.getLogger();

	/**
	 * Creates a new SingleSourceShortestPathsJob object with all mandatory parameters specified.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the path to the input graph.
	 */
	public SingleSourceShortestPathsJob(RunSpecification runSpecification, FlowlogConfiguration platformConfig,
										String inputDir, String outputPath, Graph benchmarkGraph) {
		super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
	}

	@Override
	public String getSpecializedKey() {
		var params = (SingleSourceShortestPathsParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();
		return String.format("%d", params.getSourceVertex());
	}

	@Override
	public String getSpecializedAlgorithm() throws IOException {
		var params = (SingleSourceShortestPathsParameters) runSpecification.getBenchmarkRun().getAlgorithmParameters();
		var inputFile = platformConfig.getAlgorithmsDirectory().resolve("sssp.dl");
		var inputContents = Files.readString(inputFile);
		return inputContents.replace("init(0, 0.0).", "init(" + params.getSourceVertex() + ", 0.0).");
	}

	@Override
	public void postProcess(String outputFile) throws IOException {
		var relabelScript = platformConfig.getAlgorithmsDirectory().resolve("sssp_postproc.py");
		var commandLine = new CommandLine(relabelScript.toFile());
		commandLine.addArgument(outputFile);

		String commandString = StringUtils.toString(commandLine.toStrings(), " ");
		LOG.info(String.format("Apply post-processing: [%s]", commandString));

		Executor executor = new DefaultExecutor();
		executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
		executor.setExitValue(0);

		if (executor.execute(commandLine) != 0) {
			throw new IllegalStateException("postprocessing failed");
		}
	}
}
