package science.atlarge.graphalytics.flowlog;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.domain.benchmark.BenchmarkRun;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.BenchmarkRunSetup;
import science.atlarge.graphalytics.execution.PlatformExecutionException;
import science.atlarge.graphalytics.execution.RunSpecification;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;


/**
 * Base class for all jobs in the platform driver. Configures and executes a platform job using the parameters
 * and executable specified by the subclass for a specific algorithm.
 */
public abstract class FlowlogJob {

	private static final Logger LOG = LogManager.getLogger();

	protected CommandLine commandLine;
    private final String jobId;
	private final String logPath;
	private final String inputDir;
	private final String outputFile;

	protected final RunSpecification runSpecification;
	protected final Graph benchmarkGraph;

	protected final FlowlogConfiguration platformConfig;

	/**
     * Initializes the platform job with its parameters.
	 * @param runSpecification the benchmark run specification.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the file path of the input graph dataset.
	 * @param outputFile the file path of the output graph dataset.
	 */
	public FlowlogJob(RunSpecification runSpecification, FlowlogConfiguration platformConfig,
	                  String inputDir, String outputFile, Graph benchmarkGraph) {
		BenchmarkRun benchmarkRun = runSpecification.getBenchmarkRun();
		BenchmarkRunSetup benchmarkRunSetup = runSpecification.getBenchmarkRunSetup();

		this.jobId = benchmarkRun.getId();
		this.logPath = benchmarkRunSetup.getLogDir().resolve("platform").toString();

		this.inputDir = inputDir;
		this.outputFile = outputFile;

		this.platformConfig = platformConfig;
		this.runSpecification = runSpecification;
		this.benchmarkGraph = benchmarkGraph;
	}

	public abstract String getSpecializedKey();
	public abstract String getSpecializedAlgorithm() throws IOException;
	public void postProcess(String outputFile) throws IOException {}

	private Path getCachedAlgorithmOrCompile() throws Exception {
		var key = runSpecification.getBenchmarkRun().getAlgorithm().getAcronym() + "-" + getSpecializedKey();
		Path compiledPath = platformConfig.getCompileCacheDirectory().resolve(key);
		if (!Files.exists(compiledPath)) {
			compileAlgorithm(compiledPath);
		}

		return compiledPath;
	}

	private void compileAlgorithm(Path outputPath) throws Exception {
		// Write specialized source to a .dl file
		Path sourcePath = outputPath.resolveSibling(outputPath.getFileName().toString() + ".dl");
		Files.writeString(sourcePath, getSpecializedAlgorithm());

		// Invoke the compiler
		Path compilerPath = platformConfig.getCompilerPath();
		commandLine = new CommandLine(compilerPath.toFile());

		commandLine.addArgument("--fact-dir");
		commandLine.addArgument(".");

		commandLine.addArgument("--output-dir");
		commandLine.addArgument(".");

		commandLine.addArgument("-o");
		commandLine.addArgument(outputPath.toString());

		commandLine.addArgument(sourcePath.toString());

		String commandString = StringUtils.toString(commandLine.toStrings(), " ");
		LOG.info(String.format("Compile algorithm with command-line: [%s]", commandString));

		Executor executor = new DefaultExecutor();
		executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
		executor.setExitValue(0);
        int code = executor.execute(commandLine);
		if (code != 0) {
			throw new PlatformExecutionException("failed to compile algorithm");
		}
	}

	/**
	 * Executes the platform job with the pre-defined parameters.
	 *
	 * @return the exit code
	 * @throws IOException if the platform failed to run
	 */
	public int execute() throws Exception {

		Executor executor = new DefaultExecutor();

		// Setup working directory
		Path outputDir = Paths.get(outputFile).getParent();
		Path inputPath = Paths.get(inputDir).toAbsolutePath();
		Files.createSymbolicLink(outputDir.resolve("Vertices.csv"), inputPath.resolve("Vertices.csv"));
		Files.createSymbolicLink(outputDir.resolve("Edges.csv"), inputPath.resolve("Edges.csv"));
		Files.createSymbolicLink(outputDir.resolve("Undirected.csv"), inputPath.resolve("Undirected.csv"));
		executor.setWorkingDirectory(outputDir.toFile());

		// Commandline arguments
		Path algorithmPath = getCachedAlgorithmOrCompile();
		commandLine = new CommandLine(algorithmPath.toFile());
		// Set parallelism
		commandLine.addArgument("-w");
		commandLine.addArgument(String.valueOf(platformConfig.getNumThreads()));
		String commandString = StringUtils.toString(commandLine.toStrings(), " ");
		LOG.info(String.format("Execute benchmark job with command-line [%s] and working directory %s", commandString, outputDir.toString()));

		// Forward stdout
		executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
		executor.setExitValue(0);

		ProcTimeLog.start();
		int code = executor.execute(commandLine);
		ProcTimeLog.end();

		if (code == 0) {
			postProcess(outputFile);
		}

		// Cleanup symlinks to input
		Files.delete(outputDir.resolve("Vertices.csv"));
		Files.delete(outputDir.resolve("Edges.csv"));
		Files.delete(outputDir.resolve("Undirected.csv"));

		return code;
	}

	protected String getInputDir() {
		return inputDir;
	}

	protected String getOutputFile() {
		return outputFile;
	}
}
