package steps;

import core.Dataset;

import java.util.List;

public record PipelineExecutionResult(Dataset dataset, List<StepTiming> timings, long totalNanos) {

    public PipelineExecutionResult {
        timings = List.copyOf(timings);
    }

    public double totalMillis() {
        return totalNanos / 1_000_000.0;
    }
}
