import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

public class PricePlot {
    // Draw a closing-price chart and return the SVG
    public static String draw(String symbol, List<StockPrice> actual, List<StockPrice> predicted) {
        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"800\" height=\"450\" viewBox=\"0 0 800 450\">");
        svg.append("<rect width=\"800\" height=\"450\" fill=\"white\"/>");
        svg.append("<text x=\"70\" y=\"28\" font-family=\"sans-serif\">")
                .append(escape(symbol)).append(" closing prices</text>");
        if (actual.isEmpty() && predicted.isEmpty()) {
            return svg.append("<text x=\"70\" y=\"70\">No prices in this interval</text></svg>").toString();
        }

        LocalDate first = actual.isEmpty() ? predicted.get(0).date : actual.get(0).date;
        LocalDate last = predicted.isEmpty() ? actual.get(actual.size() - 1).date : predicted.get(predicted.size() - 1).date;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (StockPrice price : actual) {
            min = Math.min(min, price.close);
            max = Math.max(max, price.close);
        }
        for (StockPrice price : predicted) {
            min = Math.min(min, price.close);
            max = Math.max(max, price.close);
        }
        // Give a flat series some vertical space
        if (min == max) {
            min -= 1;
            max += 1;
        }
        svg.append("<path d=\"M70 50 V360 H760\" fill=\"none\" stroke=\"black\"/>");
        svg.append("<text x=\"8\" y=\"58\">").append(number(max)).append("</text>");
        svg.append("<text x=\"8\" y=\"360\">").append(number(min)).append("</text>");
        svg.append("<text x=\"70\" y=\"385\">").append(first).append("</text>");
        svg.append("<text x=\"760\" y=\"385\" text-anchor=\"end\">").append(last).append("</text>");
        svg.append("<text x=\"70\" y=\"420\" fill=\"#1565c0\">Actual close</text>");
        svg.append("<text x=\"260\" y=\"420\" fill=\"#c65100\">Predicted close (calendar days)</text>");

        drawSeries(svg, actual, "actual", "#1565c0", first, last, min, max);
        drawSeries(svg, predicted, "predicted", "#c65100", first, last, min, max);
        return svg.append("</svg>").toString();
    }

    private static void drawSeries(StringBuilder svg, List<StockPrice> prices, String name, String color,
                                   LocalDate first, LocalDate last, double min, double max) {
        if (prices.isEmpty()) return;
        double days = Math.max(1, ChronoUnit.DAYS.between(first, last));
        StringBuilder points = new StringBuilder();
        for (StockPrice price : prices) {
            double x = 70 + 690 * ChronoUnit.DAYS.between(first, price.date) / days;
            double y = 360 - 310 * (price.close - min) / (max - min);
            points.append(number(x)).append(",").append(number(y)).append(" ");
        }
        svg.append("<polyline data-series=\"").append(name).append("\" fill=\"none\" stroke=\"")
                .append(color).append("\" stroke-width=\"2\" points=\"").append(points).append("\"/>");
        for (StockPrice price : prices) {
            double x = 70 + 690 * ChronoUnit.DAYS.between(first, price.date) / days;
            double y = 360 - 310 * (price.close - min) / (max - min);
            svg.append("<circle cx=\"").append(number(x)).append("\" cy=\"").append(number(y))
                    .append("\" r=\"3\" fill=\"").append(color).append("\" data-series=\"").append(name)
                    .append("\" data-date=\"").append(price.date).append("\" data-close=\"").append(price.close)
                    .append("\"><title>").append(price.date).append(": ").append(price.close).append("</title></circle>");
        }
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
