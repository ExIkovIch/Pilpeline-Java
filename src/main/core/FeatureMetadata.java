package core;

public record FeatureMetadata(
        String name,
        String source,
        FeatureKind kind,
        String imputation,
        String fillValue,
        Double mean,
        Double std,
        Boolean scaled,
        String category,
        String baseline,
        String note) {

    public FeatureMetadata merge(FeatureMetadata other) {
        return new FeatureMetadata(
                other.name != null ? other.name : name,
                other.source != null ? other.source : source,
                other.kind != null ? other.kind : kind,
                other.imputation != null ? other.imputation : imputation,
                other.fillValue != null ? other.fillValue : fillValue,
                other.mean != null ? other.mean : mean,
                other.std != null ? other.std : std,
                other.scaled != null ? other.scaled : scaled,
                other.category != null ? other.category : category,
                other.baseline != null ? other.baseline : baseline,
                other.note != null ? other.note : note);
    }

    public static FeatureMetadata imputed(String name, ColumnType type, ImputationStrategy strategy, Object fill) {
        return new FeatureMetadata(
                name,
                name,
                type == ColumnType.NUMERIC ? FeatureKind.NUMERIC : FeatureKind.CATEGORICAL,
                strategy == null ? null : strategy.name(),
                fill == null ? null : String.valueOf(fill),
                null, null, null, null, null, null);
    }

    public static FeatureMetadata categoricalSource(String name, String imputation, String fillValue) {
        return new FeatureMetadata(
                name, name, FeatureKind.CATEGORICAL, imputation, fillValue,
                null, null, null, null, null, "encoded into dummy columns");
    }

    public static FeatureMetadata oneHot(String name, String source, String imputation,
                                         String fillValue, String category, String baseline) {
        return new FeatureMetadata(
                name, source, FeatureKind.ONE_HOT, imputation, fillValue,
                null, null, null, category, baseline, null);
    }

    public static FeatureMetadata numericSource(String name) {
        return new FeatureMetadata(
                name, name, FeatureKind.NUMERIC, null, null,
                null, null, null, null, null, null);
    }

    public static FeatureMetadata scaled(String name, double mean, double std, boolean scaled) {
        return new FeatureMetadata(
                name, null, null, null, null,
                mean, std, scaled, null, null, null);
    }

    public static FeatureMetadata derived(String name, String note) {
        return new FeatureMetadata(
                name, null, FeatureKind.DERIVED, null, null,
                null, null, null, null, null, note);
    }
}
