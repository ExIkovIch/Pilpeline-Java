package steps;

public record StepTiming(String step, long nanos) {

    public double millis() {
        return nanos / 1_000_000.0;
    }
}
