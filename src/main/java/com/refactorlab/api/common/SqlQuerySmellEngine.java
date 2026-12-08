package com.refactorlab.api.common;

import com.refactorlab.api.entity.AnalysisResult;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

// SQL / JPQL sorgularındaki performans kokularını tespit eder.
// @Qualifier("sqlQueryEngine") ile açıkça istenince enjekte edilir.
@Component
@Qualifier("sqlQueryEngine")
public class SqlQuerySmellEngine implements AnalysisEngine {

    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("SQL", "JPQL");

    private static final Pattern SELECT_STAR = Pattern.compile("\\bSELECT\\s+\\*");
    private static final Pattern LEADING_WILDCARD_LIKE = Pattern.compile("\\bLIKE\\s+'%");
    // Sadece WHERE koşulunun içine bakar (ORDER BY / GROUP BY / HAVING / LIMIT öncesinde durur)
    private static final Pattern FUNCTION_ON_COLUMN = Pattern.compile(
            "\\bWHERE\\b(?:(?!\\b(?:ORDER BY|GROUP BY|HAVING|LIMIT)\\b).)*?\\b(UPPER|LOWER|YEAR|MONTH|DATE|SUBSTRING|CAST)\\s*\\(");
    private static final Pattern NESTED_IN_SUBQUERY = Pattern.compile("\\bIN\\s*\\(\\s*SELECT\\b");
    private static final Pattern MUTATION_WITHOUT_WHERE = Pattern.compile("^\\s*(UPDATE|DELETE)\\b(?!.*\\bWHERE\\b).*", Pattern.DOTALL);
    private static final Pattern SELECT_KEYWORD = Pattern.compile("\\bSELECT\\b");
    private static final Pattern WHERE_KEYWORD = Pattern.compile("\\bWHERE\\b");
    private static final Pattern LIMIT_KEYWORD = Pattern.compile("\\bLIMIT\\b");

    @Override
    public String getEngineName() {
        return "SqlQuerySmellEngine";
    }

    @Override
    public boolean supports(String theLanguage) {
        return theLanguage != null
                && SUPPORTED_LANGUAGES.contains(theLanguage.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public AnalysisResult analyze(String theSourceCode) {
        String theSql = stripCommentsAndStrings(theSourceCode).toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        String thePaddedSql = " " + theSql + " ";
        List<String> theSmells = new ArrayList<>();

        if (SELECT_STAR.matcher(theSql).find()) {
            theSmells.add("Select Star");
        }
        if (LEADING_WILDCARD_LIKE.matcher(theSql).find()) {
            theSmells.add("Leading Wildcard Like");
        }
        if (FUNCTION_ON_COLUMN.matcher(theSql).find()) {
            theSmells.add("Function On Indexed Column");
        }
        if (NESTED_IN_SUBQUERY.matcher(theSql).find()) {
            theSmells.add("Nested In Subquery");
        }
        if (MUTATION_WITHOUT_WHERE.matcher(theSql).matches()) {
            theSmells.add("Unbounded Update Or Delete");
        }
        if (AnalysisEngine.countOccurrences(thePaddedSql, " JOIN ") > 3) {
            theSmells.add("Too Many Joins");
        }
        if (AnalysisEngine.countOccurrences(thePaddedSql, " OR ") > 3) {
            theSmells.add("Or Chain");
        }
        if (SELECT_KEYWORD.matcher(theSql).find()
                && !WHERE_KEYWORD.matcher(theSql).find()
                && !LIMIT_KEYWORD.matcher(theSql).find()) {
            theSmells.add("Missing Filter");
        }

        boolean theHasSubquery = theSmells.contains("Nested In Subquery");
        boolean theFullScan = theSmells.contains("Leading Wildcard Like") || theSmells.contains("Function On Indexed Column")
                || theSmells.contains("Missing Filter");

        AnalysisResult theResult = new AnalysisResult();
        theResult.setEngineName(getEngineName());
        theResult.setDetectedSmells(theSmells.isEmpty() ? "No obvious smell" : String.join(", ", theSmells));
        theResult.setComplexityBefore(theHasSubquery ? "O(n*m)" : (theFullScan ? "O(n) full scan" : "O(log n)"));
        theResult.setComplexityAfter(theHasSubquery || theFullScan ? "O(log n) index" : theResult.getComplexityBefore());
        return theResult;
    }

    // -- / /* */ yorumlarını ve tırnaklı string içeriklerini temizler; LIKE '%...' tespiti için başlangıç '%' işaretini korur
    static String stripCommentsAndStrings(String theSourceCode) {
        if (theSourceCode == null) {
            return "";
        }
        int theLen = theSourceCode.length();
        StringBuilder theOut = new StringBuilder(theLen);
        int i = 0;
        while (i < theLen) {
            char c = theSourceCode.charAt(i);
            if (c == '-' && i + 1 < theLen && theSourceCode.charAt(i + 1) == '-') {
                theOut.append(' ');
                i += 2;
                while (i < theLen && theSourceCode.charAt(i) != '\n' && theSourceCode.charAt(i) != '\r') {
                    i++;
                }
                continue;
            }
            if (c == '/' && i + 1 < theLen && theSourceCode.charAt(i + 1) == '*') {
                theOut.append(' ');
                i += 2;
                while (i < theLen) {
                    if (theSourceCode.charAt(i) == '*' && i + 1 < theLen && theSourceCode.charAt(i + 1) == '/') {
                        i += 2;
                        break;
                    }
                    i++;
                }
                continue;
            }
            if (c == '\'') {
                i++;
                boolean theStartsWithPercent = i < theLen && theSourceCode.charAt(i) == '%';
                theOut.append(theStartsWithPercent ? "'%'" : "''");
                while (i < theLen) {
                    char theCur = theSourceCode.charAt(i);
                    if (theCur == '\\') {
                        i += (i + 1 < theLen) ? 2 : 1;
                        continue;
                    }
                    if (theCur == '\'') {
                        if (i + 1 < theLen && theSourceCode.charAt(i + 1) == '\'') {
                            i += 2;
                            continue;
                        }
                        i++;
                        break;
                    }
                    i++;
                }
                continue;
            }
            if (c == '"') {
                theOut.append("\"\"");
                i++;
                while (i < theLen) {
                    char theCur = theSourceCode.charAt(i);
                    if (theCur == '\\') {
                        i += (i + 1 < theLen) ? 2 : 1;
                        continue;
                    }
                    if (theCur == '"') {
                        if (i + 1 < theLen && theSourceCode.charAt(i + 1) == '"') {
                            i += 2;
                            continue;
                        }
                        i++;
                        break;
                    }
                    i++;
                }
                continue;
            }
            theOut.append(c);
            i++;
        }
        return theOut.toString();
    }
}
