package com.eventify.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for CSV escaping and spreadsheet formula-injection protection
 * (PRD §8.3 attendance export).
 */
class CsvUtilsTest {

    @Test
    void leavesPlainValuesUntouched() {
        assertThat(CsvUtils.escape("Student One")).isEqualTo("Student One");
        assertThat(CsvUtils.escape("R001")).isEqualTo("R001");
    }

    @Test
    void returnsEmptyStringForNull() {
        assertThat(CsvUtils.escape(null)).isEmpty();
    }

    @Test
    void quotesValuesContainingCommas() {
        assertThat(CsvUtils.escape("CSE, AIML")).isEqualTo("\"CSE, AIML\"");
    }

    @Test
    void doublesQuotesAndWrapsTheCell() {
        assertThat(CsvUtils.escape("CSE \"Quoted\""))
                .isEqualTo("\"CSE \"\"Quoted\"\"\"");
    }

    @Test
    void quotesValuesContainingNewlinesOrCarriageReturns() {
        assertThat(CsvUtils.escape("line one\nline two"))
                .isEqualTo("\"line one\nline two\"");
        assertThat(CsvUtils.escape("line one\rline two"))
                .isEqualTo("\"line one\rline two\"");
    }

    @Test
    void prefixesFormulaTriggersWithSingleQuote() {
        assertThat(CsvUtils.escape("=SUM(A1:A2)")).isEqualTo("'=SUM(A1:A2)");
        assertThat(CsvUtils.escape("+1+1")).isEqualTo("'+1+1");
        assertThat(CsvUtils.escape("-1-1")).isEqualTo("'-1-1");
        assertThat(CsvUtils.escape("@cmd")).isEqualTo("'@cmd");
    }

    @Test
    void formulaTriggerAndCommaAreBothHandled() {
        assertThat(CsvUtils.escape("=SUM(A1,A2)"))
                .isEqualTo("\"'=SUM(A1,A2)\"");
    }

    @Test
    void formulaTriggerIsDetectedBeforeQuoteEscaping() {
        assertThat(CsvUtils.escape("=HYPERLINK(\"http://evil\")"))
                .isEqualTo("\"'=HYPERLINK(\"\"http://evil\"\")\"");
    }
}
