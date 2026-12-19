package anydb.core;

import java.util.List;

public final class ConversionResult {
    private final String sql;
    private final List<String> warnings;

    public ConversionResult(String sql, List<String> warnings) {
        this.sql = sql;
        this.warnings = List.copyOf(warnings);
    }

    public String getSql() {
        return sql;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public String formatForPreview() {
        if (warnings.isEmpty()) {
            return sql;
        }
        return sql + System.lineSeparator()
                + System.lineSeparator()
                + "-- Conversion warnings (review before running):"
                + System.lineSeparator()
                + warnings.stream().map(warning -> "-- WARNING: " + warning)
                        .reduce((left, right) -> left + System.lineSeparator() + right)
                        .orElse("");
    }
}
