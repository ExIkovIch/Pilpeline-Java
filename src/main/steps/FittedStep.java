package steps;

import core.Dataset;

@FunctionalInterface
public interface FittedStep {

    Dataset transform(Dataset data);
}
