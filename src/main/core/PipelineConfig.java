package core;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public record PipelineConfig(
        int seed,
        String targetColumn,
        Set<String> ignoredColumns,
        char delimiter,
        boolean decimalComma,
        Set<String> missingTokens,
        Map<String, ImputationStrategy> imputation,
        int anomalyK,
        int clusterK,
        int targetClusters) {

    public static final Set<String> DEFAULT_MISSING_TOKENS =
            Set.of("", "NA", "N/A", "na", "n/a", "null", "NULL", "NaN", "?");

    public PipelineConfig {
        if (delimiter == '"' || delimiter == '\n' || delimiter == '\r') {
            throw new PipelineException("PipelineConfig: invalid CSV delimiter");
        }
        if (anomalyK < 1 || clusterK < 1) {
            throw new PipelineException("PipelineConfig: neighbour counts must be at least 1");
        }
        if (targetClusters < 1) {
            throw new PipelineException("PipelineConfig: targetClusters must be at least 1");
        }
        ignoredColumns = Set.copyOf(ignoredColumns);
        missingTokens = Set.copyOf(missingTokens);
        imputation = Map.copyOf(imputation);
    }

    public static PipelineConfig defaults() {
        return new PipelineConfig(42, null, Set.of(), ',', false, DEFAULT_MISSING_TOKENS, Map.of(),
                10, 10, 3);
    }

    public Set<String> excludedFeatureColumns() {
        Set<String> excluded = new LinkedHashSet<>(ignoredColumns);
        if (targetColumn != null && !targetColumn.isBlank()) {
            excluded.add(targetColumn);
        }
        return excluded;
    }

    public static PipelineConfig fromProperties(Path path) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new PipelineException("PipelineConfig: cannot read " + path, e);
        }

        int seed = Integer.parseInt(properties.getProperty("seed", "42").trim());
        String target = blankToNull(properties.getProperty("columns.target"));
        Set<String> ignored = splitCsv(properties.getProperty("columns.ignore"));
        char delimiter = parseDelimiter(properties.getProperty("csv.delimiter", ","));
        boolean decimalComma = Boolean.parseBoolean(properties.getProperty("csv.decimalComma", "false").trim());
        Set<String> tokens = properties.containsKey("csv.missingTokens")
                ? splitCsv(properties.getProperty("csv.missingTokens"))
                : DEFAULT_MISSING_TOKENS;
        Map<String, ImputationStrategy> imputation = parseImputation(properties);
        int anomalyK = Integer.parseInt(properties.getProperty("anomaly.k", "10").trim());
        int clusterK = Integer.parseInt(properties.getProperty("cluster.k", "10").trim());
        int targetClusters = Integer.parseInt(properties.getProperty("cluster.targetClusters", "3").trim());

        return new PipelineConfig(seed, target, ignored, delimiter, decimalComma, tokens, imputation,
                anomalyK, clusterK, targetClusters);
    }

    private static Map<String, ImputationStrategy> parseImputation(Properties properties) {
        Map<String, ImputationStrategy> result = new LinkedHashMap<>();
        for (String name : properties.stringPropertyNames()) {
            if (!name.startsWith("impute.")) {
                continue;
            }
            String column = name.substring("impute.".length()).trim();
            String raw = properties.getProperty(name).trim().toUpperCase(Locale.ROOT);
            try {
                result.put(column, ImputationStrategy.valueOf(raw));
            } catch (IllegalArgumentException e) {
                throw new PipelineException("PipelineConfig: unknown imputation strategy '" + raw
                        + "' for column '" + column + "'");
            }
        }
        return result;
    }

    private static char parseDelimiter(String raw) {
        String value = raw.trim();
        if (value.equals("\\t") || value.equalsIgnoreCase("TAB")) {
            return '\t';
        }
        if (value.length() != 1) {
            throw new PipelineException("PipelineConfig: csv.delimiter must be a single character, got '" + raw + "'");
        }
        return value.charAt(0);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static Set<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(",", -1))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
