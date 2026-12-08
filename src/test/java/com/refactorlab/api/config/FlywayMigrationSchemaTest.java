package com.refactorlab.api.config;

import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.entity.Role;
import com.refactorlab.api.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayMigrationSchemaTest {

    @Test
    void migrationScriptDefinesAllTablesColumnsAndIndexes() throws IOException {
        String sql = readResourceText("db/migration/V1__init.sql");

        assertThat(sql)
                .doesNotContainIgnoringCase("CREATE DATABASE")
                .doesNotContainIgnoringCase("USE refactorlab")
                .contains("CREATE TABLE IF NOT EXISTS users")
                .contains("CREATE TABLE IF NOT EXISTS roles")
                .contains("CREATE TABLE IF NOT EXISTS code_snippet")
                .contains("CREATE TABLE IF NOT EXISTS refactoring_rule")
                .contains("CREATE TABLE IF NOT EXISTS analysis_result")
                .contains("review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'")
                .contains("modernized_example")
                .contains("source_code_snapshot")
                .contains("idx_code_snippet_owner_username (owner_username)")
                .contains("idx_code_snippet_language (language)")
                .contains("idx_analysis_result_snippet_id (snippet_id)")
                .contains("idx_analysis_result_review_status (review_status)");

        List<Class<?>> entities = List.of(
                User.class,
                Role.class,
                CodeSnippet.class,
                RefactoringRule.class,
                AnalysisResult.class
        );
        for (Class<?> entity : entities) {
            Table table = entity.getAnnotation(Table.class);
            assertThat(table).as("Table annotation on %s", entity.getSimpleName()).isNotNull();
            assertThat(sql).contains("CREATE TABLE IF NOT EXISTS " + table.name());

            for (Field field : entity.getDeclaredFields()) {
                Column column = field.getAnnotation(Column.class);
                if (column != null && !column.name().isEmpty()) {
                    assertThat(sql)
                            .as("Column %s on %s", column.name(), entity.getSimpleName())
                            .contains(column.name());
                }
                JoinColumn joinColumn = field.getAnnotation(JoinColumn.class);
                if (joinColumn != null && !joinColumn.name().isEmpty()) {
                    assertThat(sql)
                            .as("JoinColumn %s on %s", joinColumn.name(), entity.getSimpleName())
                            .contains(joinColumn.name());
                }
            }
        }
    }

    @Test
    void flywayAndHibernateValidatePropertiesAreConfigured() throws IOException {
        Properties common = readProperties("application.properties");
        Properties dev = readProperties("application-dev.properties");
        Properties prod = readProperties("application-prod.properties");

        assertThat(common.getProperty("spring.flyway.baseline-on-migrate")).isEqualTo("true");
        assertThat(common.getProperty("spring.flyway.baseline-version")).isEqualTo("0");
        assertThat(dev.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(prod.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    private static String readResourceText(String resourcePath) throws IOException {
        try (InputStream stream = FlywayMigrationSchemaTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertThat(stream).as("Classpath resource %s", resourcePath).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Properties readProperties(String resourcePath) throws IOException {
        Properties props = new Properties();
        try (InputStream stream = FlywayMigrationSchemaTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertThat(stream).as("Classpath resource %s", resourcePath).isNotNull();
            props.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        return props;
    }
}
