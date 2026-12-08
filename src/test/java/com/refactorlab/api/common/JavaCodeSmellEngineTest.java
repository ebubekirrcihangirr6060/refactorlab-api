package com.refactorlab.api.common;

import com.refactorlab.api.entity.AnalysisResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JavaCodeSmellEngineTest {

    private final JavaCodeSmellEngine engine = new JavaCodeSmellEngine();

    @Test
    void supportsJavaKotlinAndCsharpCaseInsensitively() {
        assertThat(engine.supports("JAVA")).isTrue();
        assertThat(engine.supports("java")).isTrue();
        assertThat(engine.supports("KOTLIN")).isTrue();
        assertThat(engine.supports(" kotlin ")).isTrue();
        assertThat(engine.supports("CSHARP")).isTrue();

        assertThat(engine.supports("SQL")).isFalse();
        assertThat(engine.supports("JPQL")).isFalse();
        assertThat(engine.supports("PYTHON")).isFalse();
        assertThat(engine.supports("")).isFalse();
        assertThat(engine.supports(null)).isFalse();
    }

    @Test
    void detectsPositiveJavaSmellsAndComplexity() {
        StringBuilder sb = new StringBuilder();
        sb.append("public Map<String, List<Integer>> process(int a, Map<String, List<Integer>> b, int c, int d, String e) throws Exception {\n");
        sb.append("    String url = \"https://example.com\";\n");
        sb.append("    int threshold = 250;\n");
        sb.append("    if (a > 1) { if (c > 1) { if (d > 1) { if (a > 2) { threshold++; } } } }\n");
        sb.append("    if (a == 1) { } if (a == 2) { } if (a == 3) { } switch (a) { default: break; }\n");
        sb.append("    try { work(); } catch (Exception ex) { }\n");
        sb.append("    for (int i = 0; i < 10; i++) {\n");
        sb.append("        for (int j = 0; j < 10; j++) {\n");
        sb.append("            userRepository.findById(i);\n");
        sb.append("        }\n");
        sb.append("    }\n");
        sb.append("    String duplicatedLongStatementOne = computeValueWithLongSignature(a, c, d);\n");
        sb.append("    String duplicatedLongStatementOne = computeValueWithLongSignature(a, c, d);\n");
        for (int i = 0; i < 22; i++) {
            sb.append("    int v").append(i).append(" = ").append(i).append(";\n");
        }
        sb.append("    return Map.of();\n");
        sb.append("}\n");

        AnalysisResult result = engine.analyze(sb.toString());

        assertThat(result.getEngineName()).isEqualTo("JavaCodeSmellEngine");
        assertThat(result.getDetectedSmells())
                .contains("Long Method")
                .contains("Deeply Nested Conditionals")
                .contains("Complex Conditional")
                .contains("Long Parameter List")
                .contains("Magic Number")
                .contains("Swallowed Exception")
                .contains("Duplicated Code")
                .contains("N+1 Query");
        assertThat(result.getComplexityBefore()).isEqualTo("O(n^2)");
        assertThat(result.getComplexityAfter()).isEqualTo("O(n)");
    }

    @Test
    void ignoresSmellsInsideLineCommentsBlockCommentsStringsTextBlocksAndChars() {
        String code = """
                public void clean() {
                    // if (x) { if (y) { if (z) { if (w) { } } } } switch (x) { } 9999
                    /*
                     * catch (Exception e) { }
                     * void bad(int a, int b, int c, int d, int e) { }
                     * for (int i = 0; i < 10; i++) { repository.findAll(); }
                     */
                    String s1 = "if (a) { switch (b) { 12345 } } catch (Exception e) { } \\"12345\\"";
                    String s2 = \"\"\"
                            for (int i = 0; i < 5; i++) { dao.findById(i); }
                            switch (x) { case 1: break; }
                            void many(int a, int b, int c, int d, int e) { }
                            \"\"\";
                    char openBrace = '{';
                    char quote = '"';
                    int ok = 1;
                }
                """;

        AnalysisResult result = engine.analyze(code);

        assertThat(result.getDetectedSmells()).isEqualTo("No obvious smell");
        assertThat(result.getComplexityBefore()).isEqualTo("O(1)");
        assertThat(result.getComplexityAfter()).isEqualTo("O(1)");
    }

    @Test
    void commentOnlyLinesDoNotTriggerLongMethodOrDuplicatedCode() {
        StringBuilder sb = new StringBuilder("public void small() {\n");
        for (int i = 0; i < 35; i++) {
            sb.append("    // This is a long repeated documentation comment line exceeding 25 chars\n");
        }
        sb.append("    int x = 1;\n}");

        AnalysisResult result = engine.analyze(sb.toString());

        assertThat(result.getDetectedSmells()).isEqualTo("No obvious smell");
    }

    @Test
    void genericParametersAreCountedCorrectlyWithoutFalseLongParameterList() {
        String fourGenericParams = """
                public Map<String, List<Integer>> merge(
                        Map<String, List<Integer>> first,
                        Map<String, Map<Integer, List<String>>> second,
                        BiFunction<String, Integer, Map<String, Long>> mapper,
                        Set<Pair<String, Integer>> seen) {
                    return Map.of();
                }
                """;

        AnalysisResult fourResult = engine.analyze(fourGenericParams);
        assertThat(fourResult.getDetectedSmells()).isEqualTo("No obvious smell");

        String fiveParamsWithGenerics = """
                public void saveAll(
                        Map<String, List<Integer>> first,
                        List<String> second,
                        Set<Integer> third,
                        String fourth,
                        boolean fifth) {
                    int ok = 1;
                }
                """;

        AnalysisResult fiveResult = engine.analyze(fiveParamsWithGenerics);
        assertThat(fiveResult.getDetectedSmells()).contains("Long Parameter List");
        assertThat(JavaCodeSmellEngine.countParameters(
                "Map<String, List<Integer>> a, Map<Integer, Set<String>> b")).isEqualTo(2);
    }

    @Test
    void methodCallWithManyArgumentsAndStreamFindFirstDoNotFalsePositive() {
        String code = """
                public void run(List<String> items) {
                    format(a, b, c, d, e, f);
                    for (String item : items) {
                        items.stream().findFirst().ifPresent(System.out::println);
                    }
                }
                """;

        AnalysisResult result = engine.analyze(code);

        assertThat(result.getDetectedSmells()).isEqualTo("No obvious smell");
        assertThat(result.getComplexityBefore()).isEqualTo("O(n)");
    }

    @Test
    void commentOnlyCatchBlockIsDetectedAsSwallowedException() {
        String code = """
                public void parse() {
                    try {
                        read();
                    } catch (Exception e) {
                        // intentionally ignored
                    }
                }
                """;

        AnalysisResult result = engine.analyze(code);

        assertThat(result.getDetectedSmells()).contains("Swallowed Exception");
    }
}
