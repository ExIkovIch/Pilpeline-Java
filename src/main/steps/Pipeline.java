package steps;

import core.Dataset;
import core.PipelineException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Pipeline {

    private final List<PipelineStep> steps;

    public Pipeline(List<PipelineStep> steps) {
        Objects.requireNonNull(steps, "steps");
        if (steps.isEmpty()) {
            throw new PipelineException("Pipeline: at least one step is required");
        }
        this.steps = List.copyOf(steps);
    }

    public FittedPipeline fit(Dataset trainingData) {
        List<String> names = new ArrayList<>(steps.size());
        List<FittedStep> fitted = new ArrayList<>(steps.size());
        Dataset current = trainingData;
        for (PipelineStep step : steps) {
            names.add(step.name());
            FittedStep fittedStep = step.fit(current);
            fitted.add(fittedStep);
            current = fittedStep.transform(current);
        }
        return new FittedPipeline(names, fitted);
    }

    public List<String> stepNames() {
        return steps.stream().map(PipelineStep::name).toList();
    }
}
