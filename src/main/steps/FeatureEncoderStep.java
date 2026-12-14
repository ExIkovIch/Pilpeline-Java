package steps;

import core.CategoricalColumn;
import core.Column;
import core.ColumnType;
import core.Dataset;
import core.FeatureMetadata;
import core.FeatureStore;
import core.PipelineException;
import structures.ChainingHashTable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public final class FeatureEncoderStep implements PipelineStep {

    private FeatureStore featureStore = new FeatureStore();

    @Override
    public void attachFeatureStore(FeatureStore store) {
        this.featureStore = store;
    }

    @Override
    public String name() {
        return "encoding";
    }

    @Override
    public FittedStep fit(Dataset data) {
        Map<String, Vocabulary> vocabularies = new LinkedHashMap<>();
        for (Column column : data.columns()) {
            if (column.type() != ColumnType.CATEGORICAL) {
                continue;
            }
            TreeSet<String> categories = new TreeSet<>();
            for (int i = 0; i < column.size(); i++) {
                if (!column.isMissing(i)) {
                    categories.add(((CategoricalColumn) column).get(i));
                }
            }

            List<String> dummies = new ArrayList<>(categories);
            String baseline = dummies.isEmpty() ? null : dummies.remove(0);
            ChainingHashTable<String, Integer> indexByCategory = new ChainingHashTable<>();
            for (int i = 0; i < dummies.size(); i++) {
                indexByCategory.put(dummies.get(i), i);
            }
            vocabularies.put(column.name(), new Vocabulary(List.copyOf(dummies), indexByCategory));

            FeatureMetadata source = featureStore.get(column.name());
            String imputation = source == null ? null : source.imputation();
            String fill = source == null ? null : source.fillValue();
            featureStore.record(FeatureMetadata.categoricalSource(column.name(), imputation, fill));
            for (String category : dummies) {
                featureStore.record(FeatureMetadata.oneHot(column.name() + "=" + category,
                        column.name(), imputation, fill, category, baseline));
            }
        }

        Map<String, Vocabulary> frozen = Map.copyOf(vocabularies);
        return dataset -> apply(dataset, frozen);
    }

    private static Dataset apply(Dataset dataset, Map<String, Vocabulary> vocabularies) {
        List<Column> columns = new ArrayList<>(dataset.width());
        for (Column column : dataset.columns()) {
            if (column.type() != ColumnType.CATEGORICAL) {
                columns.add(column);
                continue;
            }

            Vocabulary vocabulary = vocabularies.get(column.name());
            if (vocabulary == null) {
                throw new PipelineException("FeatureEncoderStep: no vocabulary for column '" + column.name() + "'");
            }
            CategoricalColumn categorical = (CategoricalColumn) column;
            int width = vocabulary.categories().size();
            double[][] dummies = new double[width][column.size()];

            for (int i = 0; i < column.size(); i++) {
                if (categorical.isMissing(i)) {
                    throw new PipelineException("FeatureEncoderStep: missing value in column '"
                            + column.name() + "'; imputation must run first");
                }
                Integer index = vocabulary.indexByCategory().get(categorical.get(i));
                if (index != null) {
                    dummies[index][i] = 1.0;
                }
            }

            for (int d = 0; d < width; d++) {
                columns.add(Column.numeric(column.name() + "=" + vocabulary.categories().get(d), dummies[d]));
            }
        }
        return Dataset.of(columns, dataset.recordIds());
    }

    private record Vocabulary(List<String> categories, ChainingHashTable<String, Integer> indexByCategory) {
    }
}
