package steps;

import core.Dataset;

import java.util.ArrayList;
import java.util.List;

public final class FittedPipeline {

    private final List<String> stepNames;
    private final List<FittedStep> steps;

    public FittedPipeline(List<String> stepNames, List<FittedStep> steps) {
        this.stepNames = List.copyOf(stepNames);
        this.steps = List.copyOf(steps);
    }

    public PipelineExecutionResult run(Dataset dataset) {
        List<StepTiming> timings = new ArrayList<>(steps.size());
        Dataset current = dataset;
        long totalStart = System.nanoTime();
        for (int i = 0; i < steps.size(); i++) {
            long start = System.nanoTime();
            current = steps.get(i).transform(current);
            timings.add(new StepTiming(stepNames.get(i), System.nanoTime() - start));
        }
        long total = System.nanoTime() - totalStart;
        return new PipelineExecutionResult(current, timings, total);
    }

    public Dataset transform(Dataset dataset) {
        Dataset current = dataset;
        for (FittedStep step : steps) {
            current = step.transform(current);
        }
        return current;
    }

    public List<String> stepNames() {
        return stepNames;
    }
}
