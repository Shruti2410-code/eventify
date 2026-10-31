package com.eventify.util;

/**
 * CSV cell escaping for attendance export (PRD §8.3).
 *
 * <p>Cells are quoted when they contain a comma, quote, CR or LF, and embedded
 * quotes are doubled. Cells that begin with {@code =}, {@code +}, {@code -} or
 * {@code @} are prefixed with a single quote to prevent spreadsheet formula
 * injection.
 */
public final class CsvUtils {

    private CsvUtils() {
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }

        String escaped = value;
        if (!escaped.isEmpty() && isFormulaTrigger(escaped.charAt(0))) {
            escaped = "'" + escaped;
        }

        if (escaped.indexOf(',') >= 0
                || escaped.indexOf('"') >= 0
                || escaped.indexOf('\n') >= 0
                || escaped.indexOf('\r') >= 0) {
            escaped = "\"" + escaped.replace("\"", "\"\"") + "\"";
        }

        return escaped;
    }

    private static boolean isFormulaTrigger(char firstCharacter) {
        return firstCharacter == '=' || firstCharacter == '+'
                || firstCharacter == '-' || firstCharacter == '@';
    }
}
