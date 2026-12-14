package viz;

import core.Column;
import core.ColumnType;
import core.Dataset;
import core.NumericColumn;
import core.PipelineException;
import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.XYSeries;
import steps.AnomalyDetectionStep;
import steps.KruskalClustererStep;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ChartExporter {

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private static final Set<String> SERVICE_COLUMNS = Set.of(
            AnomalyDetectionStep.SCORE_COLUMN,
            AnomalyDetectionStep.FLAG_COLUMN,
            KruskalClustererStep.CLUSTER_COLUMN);

    private ChartExporter() {
    }

    public static void anomalyScatter(Dataset dataset, Path output) {
        NumericColumn flag = numeric(dataset, AnomalyDetectionStep.FLAG_COLUMN);
        int[] groups = new int[dataset.size()];
        for (int i = 0; i < dataset.size(); i++) {
            groups[i] = flag.get(i) > 0.5 ? 1 : 0;
        }
        String[] axes = topDiscriminatingFeatures(dataset, groups, SERVICE_COLUMNS, 2);
        XYChart chart = chart("Anomaly detection", axes[0], axes[1]);
        chart.getStyler().setDefaultSeriesRenderStyle(XYSeries.XYSeriesRenderStyle.Scatter);
        NumericColumn x = numeric(dataset, axes[0]);
        NumericColumn y = numeric(dataset, axes[1]);

        List<Double> inlierX = new ArrayList<>();
        List<Double> inlierY = new ArrayList<>();
        List<Double> outlierX = new ArrayList<>();
        List<Double> outlierY = new ArrayList<>();
        for (int i = 0; i < dataset.size(); i++) {
            if (flag.get(i) > 0.5) {
                outlierX.add(x.get(i));
                outlierY.add(y.get(i));
            } else {
                inlierX.add(x.get(i));
                inlierY.add(y.get(i));
            }
        }
        addSeries(chart, "inliers", inlierX, inlierY);
        addSeries(chart, "outliers", outlierX, outlierY);
        save(chart, output);
    }

    public static void clusterScatter(Dataset dataset, Path output) {
        NumericColumn cluster = numeric(dataset, KruskalClustererStep.CLUSTER_COLUMN);
        int[] groups = new int[dataset.size()];
        for (int i = 0; i < dataset.size(); i++) {
            groups[i] = (int) cluster.get(i);
        }
        String[] axes = topDiscriminatingFeatures(dataset, groups, SERVICE_COLUMNS, 2);
        XYChart chart = chart("Clusters", axes[0], axes[1]);
        chart.getStyler().setDefaultSeriesRenderStyle(XYSeries.XYSeriesRenderStyle.Scatter);
        NumericColumn x = numeric(dataset, axes[0]);
        NumericColumn y = numeric(dataset, axes[1]);

        Map<Integer, List<Double>> xs = new LinkedHashMap<>();
        Map<Integer, List<Double>> ys = new LinkedHashMap<>();
        for (int i = 0; i < dataset.size(); i++) {
            int id = (int) cluster.get(i);
            xs.computeIfAbsent(id, key -> new ArrayList<>()).add(x.get(i));
            ys.computeIfAbsent(id, key -> new ArrayList<>()).add(y.get(i));
        }
        for (Map.Entry<Integer, List<Double>> entry : xs.entrySet()) {
            int id = entry.getKey();
            String name = id < 0 ? "anomaly" : "cluster " + id;
            addSeries(chart, name, entry.getValue(), ys.get(id));
        }
        save(chart, output);
    }

    public static void thresholdChart(double[] thresholds, int[] flagged, double[] f1,
                                      double chosenThreshold, Path output) {
        if (thresholds.length != flagged.length || thresholds.length != f1.length) {
            throw new PipelineException("ChartExporter: threshold arrays have different sizes");
        }
        int width = 1000;
        int height = 600;
        int left = 90;
        int right = 110;
        int top = 70;
        int bottom = 80;
        int plotWidth = width - left - right;
        int plotHeight = height - top - bottom;

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);

        int maxFlagged = 1;
        for (int value : flagged) {
            maxFlagged = Math.max(maxFlagged, value);
        }

        graphics.setColor(Color.DARK_GRAY);
        graphics.drawRect(left, top, plotWidth, plotHeight);
        graphics.setFont(new Font("SansSerif", Font.PLAIN, 12));

        for (int i = 0; i <= 5; i++) {
            int value = maxFlagged * i / 5;
            int y = top + plotHeight - plotHeight * i / 5;
            graphics.drawString(String.valueOf(value), left - 35, y + 4);
            graphics.drawString(String.format(Locale.ROOT, "%.1f", i / 5.0),
                    left + plotWidth + 8, y + 4);
        }

        double step = plotWidth / (double) thresholds.length;
        for (int i = 0; i < thresholds.length; i++) {
            int center = (int) (left + step * (i + 0.5));
            String label = String.format(Locale.ROOT, "%.1f", thresholds[i]);
            graphics.drawString(label, center - 12, top + plotHeight + 20);

            int barHeight = (int) (flagged[i] / (double) maxFlagged * plotHeight);
            int barWidth = (int) (step * 0.55);
            int barX = center - barWidth / 2;
            int barY = top + plotHeight - barHeight;
            graphics.setColor(new Color(90, 140, 210));
            graphics.fillRect(barX, barY, barWidth, barHeight);
            graphics.setColor(Color.DARK_GRAY);
            graphics.drawRect(barX, barY, barWidth, barHeight);
            graphics.drawString(String.valueOf(flagged[i]), center - 6, barY - 4);
        }

        graphics.setColor(new Color(200, 60, 60));
        graphics.setStroke(new BasicStroke(2.5f));
        int previousX = -1;
        int previousY = -1;
        for (int i = 0; i < thresholds.length; i++) {
            int x = (int) (left + step * (i + 0.5));
            int y = (int) (top + (1.0 - f1[i]) * plotHeight);
            if (previousX >= 0) {
                graphics.drawLine(previousX, previousY, x, y);
            }
            graphics.fillOval(x - 4, y - 4, 8, 8);
            previousX = x;
            previousY = y;
        }

        int chosenIndex = 0;
        for (int i = 1; i < thresholds.length; i++) {
            if (Math.abs(thresholds[i] - chosenThreshold)
                    < Math.abs(thresholds[chosenIndex] - chosenThreshold)) {
                chosenIndex = i;
            }
        }
        int chosenX = (int) (left + step * (chosenIndex + 0.5));
        graphics.setColor(new Color(40, 140, 80));
        graphics.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{6.0f, 4.0f}, 0.0f));
        graphics.drawLine(chosenX, top, chosenX, top + plotHeight);
        graphics.drawString("chosen " + String.format(Locale.ROOT, "%.1f", chosenThreshold),
                chosenX - 30, top - 10);

        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font("SansSerif", Font.BOLD, 18));
        graphics.drawString("Anomaly threshold calibration", left, 35);
        graphics.setFont(new Font("SansSerif", Font.PLAIN, 12));
        graphics.drawString("threshold", left + plotWidth / 2 - 25, height - 25);
        graphics.drawString("flagged", left - 60, top - 10);
        graphics.drawString("F1", left + plotWidth + 10, top - 10);

        graphics.setColor(new Color(90, 140, 210));
        graphics.fillRect(left + plotWidth - 170, top + 10, 12, 12);
        graphics.setColor(Color.BLACK);
        graphics.drawString("flagged", left + plotWidth - 150, top + 21);
        graphics.setColor(new Color(200, 60, 60));
        graphics.drawLine(left + plotWidth - 170, top + 40, left + plotWidth - 158, top + 40);
        graphics.setColor(Color.BLACK);
        graphics.drawString("F1", left + plotWidth - 150, top + 44);
        graphics.setColor(new Color(40, 140, 80));
        graphics.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{6.0f, 4.0f}, 0.0f));
        graphics.drawLine(left + plotWidth - 170, top + 60, left + plotWidth - 158, top + 60);
        graphics.setColor(Color.BLACK);
        graphics.drawString("chosen", left + plotWidth - 150, top + 64);

        graphics.dispose();
        save(image, output);
    }

    private static String[] topDiscriminatingFeatures(Dataset dataset, int[] groups,
                                                      Set<String> excluded, int count) {
        if (groups.length != dataset.size()) {
            throw new PipelineException("ChartExporter: groups size does not match dataset size");
        }
        List<String> all = new ArrayList<>();
        List<String> continuous = new ArrayList<>();
        for (Column column : dataset.columns()) {
            if (column.type() == ColumnType.NUMERIC && !excluded.contains(column.name())) {
                all.add(column.name());
                if (!isBinary((NumericColumn) column)) {
                    continuous.add(column.name());
                }
            }
        }
        List<String> candidates = continuous.size() >= count ? continuous : all;
        candidates.sort((a, b) -> Double.compare(discrimination(dataset, b, groups),
                discrimination(dataset, a, groups)));
        return candidates.subList(0, Math.min(count, candidates.size())).toArray(new String[0]);
    }

    private static boolean isBinary(NumericColumn column) {
        for (int i = 0; i < column.size(); i++) {
            double value = column.get(i);
            if (value != 0.0 && value != 1.0) {
                return false;
            }
        }
        return true;
    }

    private static double discrimination(Dataset dataset, String name, int[] groups) {
        NumericColumn column = numeric(dataset, name);
        Map<Integer, double[]> statistics = new HashMap<>();
        double total = 0.0;
        for (int i = 0; i < column.size(); i++) {
            total += column.get(i);
            double[] statisticsForGroup = statistics.computeIfAbsent(groups[i], key -> new double[2]);
            statisticsForGroup[0] += column.get(i);
            statisticsForGroup[1] += 1.0;
        }
        double overallMean = total / column.size();

        double between = 0.0;
        for (double[] group : statistics.values()) {
            double groupMean = group[0] / group[1];
            between += group[1] * (groupMean - overallMean) * (groupMean - overallMean);
        }
        double within = 0.0;
        for (int i = 0; i < column.size(); i++) {
            double[] group = statistics.get(groups[i]);
            double groupMean = group[0] / group[1];
            double delta = column.get(i) - groupMean;
            within += delta * delta;
        }
        if (within == 0.0) {
            return between > 0.0 ? Double.MAX_VALUE : 0.0;
        }
        return between / within;
    }

    private static XYChart chart(String title, String xAxis, String yAxis) {
        return new XYChartBuilder()
                .width(900)
                .height(600)
                .title(title)
                .xAxisTitle(xAxis)
                .yAxisTitle(yAxis)
                .build();
    }

    private static void addSeries(XYChart chart, String name, List<Double> x, List<Double> y) {
        if (x.isEmpty()) {
            return;
        }
        chart.addSeries(name, x, y);
    }

    private static NumericColumn numeric(Dataset dataset, String name) {
        Column column = dataset.column(name);
        if (!(column instanceof NumericColumn numeric)) {
            throw new PipelineException("ChartExporter: column '" + name + "' is not numeric");
        }
        return numeric;
    }

    private static void save(XYChart chart, Path output) {
        try {
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            BitmapEncoder.saveBitmap(chart, output.toString(), BitmapEncoder.BitmapFormat.PNG);
        } catch (IOException e) {
            throw new PipelineException("ChartExporter: cannot write " + output, e);
        }
    }

    private static void save(BufferedImage image, Path output) {
        try {
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            ImageIO.write(image, "png", output.toFile());
        } catch (IOException e) {
            throw new PipelineException("ChartExporter: cannot write " + output, e);
        }
    }
}
