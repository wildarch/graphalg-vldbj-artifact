package science.atlarge.graphalytics.flowlog.algorithms.wcc;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.configuration.GraphalyticsExecutionException;
import science.atlarge.graphalytics.flowlog.FlowlogConfiguration;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.RunSpecification;
import science.atlarge.graphalytics.flowlog.FlowlogJob;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Weakly Connected Components job implementation for FlowLog. This class is responsible for formatting WCC-specific
 * arguments to be passed to the platform executable, and does not include the implementation of the algorithm.
 */
public final class WeaklyConnectedComponents extends FlowlogJob {
    protected static final Logger LOG = LogManager.getLogger();

    /**
     * Creates a new WeaklyConnectedComponents object with all mandatory parameters specified.
     * @param platformConfig the platform configuration.
     * @param inputDir       the path to the input graph.
     */
    public WeaklyConnectedComponents(RunSpecification runSpecification, FlowlogConfiguration platformConfig,
                                     String inputDir, String outputPath, Graph benchmarkGraph) {
        super(runSpecification, platformConfig, inputDir, outputPath, benchmarkGraph);
    }

    @Override
    public String getSpecializedKey() {
        return "";
    }

    @Override
    public String getSpecializedAlgorithm() throws IOException {
        Path input = platformConfig.getAlgorithmsDirectory().resolve("wcc.dl");
        return Files.readString(input);
    }

    @Override
    public void postProcess(String outputFile) throws IOException {
        Path outputPath = Paths.get(outputFile);
        Path outputDir = outputPath.getParent();

        // Copy to expected output path
        Files.copy(outputDir.resolve("CC.csv"), outputPath);

        // Replace tabs with commas
        CommandLine commandLine = new CommandLine("sed");
        commandLine.addArgument("-i");
        commandLine.addArgument("s/\\t/ /g", false);
        commandLine.addArgument(outputFile);

        String commandString = StringUtils.toString(commandLine.toStrings(), " ");
        LOG.info(String.format("Execute post-process with command-line: [%s]", commandString));

        Executor executor = new DefaultExecutor();
        executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
        executor.setExitValue(0);
        int code = executor.execute(commandLine);

        if (code != 0) {
            throw new GraphalyticsExecutionException("failed to post-process output");
        }

        // Throw away files we don't need anymore
        Files.delete(outputDir.resolve("CC.csv"));
    }
}
