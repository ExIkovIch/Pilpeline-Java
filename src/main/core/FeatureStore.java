package core;

import structures.ChainingHashTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class FeatureStore {

    private final ChainingHashTable<String, FeatureMetadata> table = new ChainingHashTable<>();
    private final List<String> order = new ArrayList<>();

    public void record(FeatureMetadata metadata) {
        if (metadata == null) {
            return;
        }
        FeatureMetadata existing = table.get(metadata.name());
        if (existing == null) {
            order.add(metadata.name());
            table.put(metadata.name(), metadata);
        } else {
            table.put(metadata.name(), existing.merge(metadata));
        }
    }

    public FeatureMetadata get(String name) {
        return table.get(name);
    }

    public List<FeatureMetadata> all() {
        List<FeatureMetadata> result = new ArrayList<>(order.size());
        for (String name : order) {
            result.add(table.get(name));
        }
        return result;
    }

    public String toCsv() {
        StringBuilder builder = new StringBuilder();
        builder.append("name,source,kind,imputation,fill,mean,std,scaled,category,baseline,note\n");
        for (FeatureMetadata metadata : all()) {
            builder.append(cell(metadata.name())).append(',')
                    .append(cell(metadata.source())).append(',')
                    .append(cell(metadata.kind() == null ? null : metadata.kind().name())).append(',')
                    .append(cell(metadata.imputation())).append(',')
                    .append(cell(metadata.fillValue())).append(',')
                    .append(cell(metadata.mean())).append(',')
                    .append(cell(metadata.std())).append(',')
                    .append(cell(metadata.scaled())).append(',')
                    .append(cell(metadata.category())).append(',')
                    .append(cell(metadata.baseline())).append(',')
                    .append(cell(metadata.note())).append('\n');
        }
        return builder.toString();
    }

    private static String cell(Object value) {
        if (value == null) {
            return "";
        }
        String text;
        if (value instanceof Double number) {
            text = String.format(Locale.ROOT, "%.4f", number);
        } else {
            text = String.valueOf(value);
        }
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
