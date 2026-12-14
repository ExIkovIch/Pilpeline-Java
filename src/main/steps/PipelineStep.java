package steps;

import core.Dataset;
import core.FeatureStore;

public interface PipelineStep {

    String name();

    FittedStep fit(Dataset data);

    default void attachFeatureStore(FeatureStore store) {
    }
}
