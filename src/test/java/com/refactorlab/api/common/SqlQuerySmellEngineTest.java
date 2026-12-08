package com.refactorlab.api.common;

import com.refactorlab.api.entity.AnalysisResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SqlQuerySmellEngineTest {

    private final SqlQuerySmellEngine engine = new SqlQuerySmellEngine();

    @Test
    void supportsSqlAndJpqlCaseInsensitively() {
        assertThat(engine.supports("SQL")).isTrue();
        assertThat(engine.supports("sql")).isTrue();
        assertThat(engine.supports("JPQL")).isTrue();
        assertThat(engine.supports(" jpql ")).isTrue();

        assertThat(engine.supports("JAVA")).isFalse();
        assertThat(engine.supports("KOTLIN")).isFalse();
        assertThat(engine.supports("CSHARP")).isFalse();
        assertThat(engine.supports("PYTHON")).isFalse();
        assertThat(engine.supports("")).isFalse();
        assertThat(engine.supports(null)).isFalse();
    }

    @Test
    void detectsSelectSmellsAndComplexity() {
        String sql = """
                SELECT * FROM orders o
                JOIN a ON o.id = a.order_id
                JOIN b ON o.id = b.order_id
                JOIN c ON o.id = c.order_id
                JOIN d ON o.id = d.order_id
                WHERE UPPER(o.status) LIKE '%NEW%'
                  AND o.customer_id IN (SELECT id FROM customers)
                  AND (o.x = 1 OR o.x = 2 OR o.x = 3 OR o.x = 4 OR o.x = 5)
                """;

        AnalysisResult result = engine.analyze(sql);

        assertThat(result.getEngineName()).isEqualTo("SqlQuerySmellEngine");
        assertThat(result.getDetectedSmells())
                .contains("Select Star")
                .contains("Leading Wildcard Like")
                .contains("Function On Indexed Column")
                .contains("Nested In Subquery")
                .contains("Too Many Joins")
                .contains("Or Chain");
        assertThat(result.getComplexityBefore()).isEqualTo("O(n*m)");
        assertThat(result.getComplexityAfter()).isEqualTo("O(log n) index");
    }

    @Test
    void detectsMissingFilterAndUnboundedMutationEvenWithWhereInComment() {
        AnalysisResult missingFilter = engine.analyze("SELECT id, title FROM code_snippet -- WHERE id = 1");
        assertThat(missingFilter.getDetectedSmells()).isEqualTo("Missing Filter");
        assertThat(missingFilter.getComplexityBefore()).isEqualTo("O(n) full scan");

        AnalysisResult unboundedDelete = engine.analyze("DELETE FROM orders -- WHERE id = 1");
        assertThat(unboundedDelete.getDetectedSmells()).isEqualTo("Unbounded Update Or Delete");
    }

    @Test
    void ignoresSmellsInsideSqlCommentsAndQuotedStrings() {
        String sql = """
                -- SELECT * FROM users OR a OR b OR c OR d JOIN x JOIN y JOIN z JOIN w
                /* DELETE FROM orders; WHERE UPPER(name) LIKE '%abc%' IN (SELECT id FROM t) */
                SELECT id, 'SELECT * FROM t WHERE UPPER(x) LIKE ''%foo%'' OR 1=1 OR 2=2 OR 3=3 OR 4=4' AS note,
                       "SELECT * JOIN a JOIN b JOIN c JOIN d" AS col_alias
                FROM customer
                WHERE name = '-- not a comment'
                  AND status LIKE 'active%'
                  AND code = '%SELECT *'
                LIMIT 20
                """;

        AnalysisResult result = engine.analyze(sql);

        assertThat(result.getDetectedSmells()).isEqualTo("No obvious smell");
        assertThat(result.getComplexityBefore()).isEqualTo("O(log n)");
        assertThat(result.getComplexityAfter()).isEqualTo("O(log n)");
    }

    @Test
    void cleanBoundedQueryAndFunctionsOutsideWhereHaveNoSmells() {
        String sql = """
                SELECT UPPER(c.name), c.id
                FROM customer c
                WHERE c.id = 42
                ORDER BY LOWER(c.name)
                """;

        AnalysisResult result = engine.analyze(sql);

        assertThat(result.getDetectedSmells()).isEqualTo("No obvious smell");
        assertThat(result.getComplexityBefore()).isEqualTo("O(log n)");
        assertThat(result.getComplexityAfter()).isEqualTo("O(log n)");
    }
}
