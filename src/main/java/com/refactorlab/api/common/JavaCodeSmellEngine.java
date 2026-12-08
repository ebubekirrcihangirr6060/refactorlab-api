package com.refactorlab.api.common;

import com.refactorlab.api.entity.AnalysisResult;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Uygulama kodundaki (Java vb.) kod kokularını kural tabanlı tespit eder.
// @Primary: AnalysisEngine istenip qualifier verilmezse bu enjekte edilir.
@Component
@Primary
public class JavaCodeSmellEngine implements AnalysisEngine {

    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("JAVA", "KOTLIN", "CSHARP");
    private static final Set<String> NON_METHOD_KEYWORDS = Set.of(
            "if", "for", "while", "switch", "catch", "synchronized",
            "when", "foreach", "using", "lock", "return", "throw", "new", "assert"
    );

    private static final Pattern METHOD_HEADER_CANDIDATE = Pattern.compile("\\b(\\w+)\\s*\\(");
    private static final Pattern IF_STATEMENT = Pattern.compile("\\bif\\s*\\(");
    private static final Pattern SWITCH_KEYWORD = Pattern.compile("\\bswitch\\b");
    private static final Pattern MAGIC_NUMBER = Pattern.compile("[^\\w.](\\d{2,})[^\\w.]");
    private static final Pattern EMPTY_CATCH = Pattern.compile("catch\\s*\\([^)]*\\)\\s*\\{\\s*}");
    private static final Pattern LOOP = Pattern.compile("\\b(for|while)\\s*\\(");
    // Veritabanı çağrısı işaretleri (stream'in findFirst/findAny metotları hariç)
    private static final Pattern DB_CALL_IN_CODE = Pattern.compile("(?i)(\\bfind(?!First|Any)\\w*\\(|createQuery|executeQuery|repository\\.|dao\\.)");

    @Override
    public String getEngineName() {
        return "JavaCodeSmellEngine";
    }

    @Override
    public boolean supports(String theLanguage) {
        return theLanguage != null
                && SUPPORTED_LANGUAGES.contains(theLanguage.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public AnalysisResult analyze(String theSourceCode) {
        String theCleanCode = stripCommentsAndStrings(theSourceCode);
        List<String> theSmells = new ArrayList<>();
        String[] theLines = theCleanCode.split("\\R");

        if (countNonBlankLines(theLines) > 30) {
            theSmells.add("Long Method");
        }
        if (maxNestingDepth(theCleanCode) > 3) {
            theSmells.add("Deeply Nested Conditionals");
        }
        if (countPatternMatches(IF_STATEMENT, theCleanCode) > 5
                || SWITCH_KEYWORD.matcher(theCleanCode).find()) {
            theSmells.add("Complex Conditional");
        }
        if (hasLongParameterList(theCleanCode)) {
            theSmells.add("Long Parameter List");
        }
        if (MAGIC_NUMBER.matcher(theCleanCode).find()) {
            theSmells.add("Magic Number");
        }
        if (EMPTY_CATCH.matcher(theCleanCode).find()) {
            theSmells.add("Swallowed Exception");
        }
        if (hasDuplicatedLines(theLines)) {
            theSmells.add("Duplicated Code");
        }

        Set<Integer> theLoopBraces = findLoopBodyBraces(theCleanCode);
        int theLoopDepth = maxLoopDepth(theCleanCode, theLoopBraces);
        boolean theDbCallInLoop = hasDbCallInsideLoop(theCleanCode, theLoopBraces);
        if (theDbCallInLoop) {
            theSmells.add("N+1 Query");
        }

        AnalysisResult theResult = new AnalysisResult();
        theResult.setEngineName(getEngineName());
        theResult.setDetectedSmells(theSmells.isEmpty() ? "No obvious smell" : String.join(", ", theSmells));
        theResult.setComplexityBefore(theLoopDepth >= 2 ? "O(n^" + theLoopDepth + ")" : (theLoopDepth == 1 ? "O(n)" : "O(1)"));
        theResult.setComplexityAfter(theDbCallInLoop || theLoopDepth >= 2 ? "O(n)" : theResult.getComplexityBefore());
        return theResult;
    }

    // Yorum (// ve /* */) ile string/text-block/char değişmezlerini temizler; satır yapısını korur
    static String stripCommentsAndStrings(String theSourceCode) {
        if (theSourceCode == null) {
            return "";
        }
        int theLen = theSourceCode.length();
        StringBuilder theOut = new StringBuilder(theLen);
        int i = 0;
        while (i < theLen) {
            char c = theSourceCode.charAt(i);
            if (c == '/' && i + 1 < theLen) {
                char theNext = theSourceCode.charAt(i + 1);
                if (theNext == '/') {
                    theOut.append(' ');
                    i += 2;
                    while (i < theLen && theSourceCode.charAt(i) != '\n' && theSourceCode.charAt(i) != '\r') {
                        i++;
                    }
                    continue;
                }
                if (theNext == '*') {
                    theOut.append(' ');
                    i += 2;
                    while (i < theLen) {
                        char theCur = theSourceCode.charAt(i);
                        if (theCur == '*' && i + 1 < theLen && theSourceCode.charAt(i + 1) == '/') {
                            i += 2;
                            break;
                        }
                        if (theCur == '\n') {
                            theOut.append('\n');
                        }
                        i++;
                    }
                    continue;
                }
            }
            if (c == '"') {
                if (i + 2 < theLen && theSourceCode.charAt(i + 1) == '"' && theSourceCode.charAt(i + 2) == '"') {
                    theOut.append("\"\"");
                    i += 3;
                    while (i < theLen) {
                        char theCur = theSourceCode.charAt(i);
                        if (theCur == '\\') {
                            i += (i + 1 < theLen) ? 2 : 1;
                            continue;
                        }
                        if (theCur == '"' && i + 2 < theLen
                                && theSourceCode.charAt(i + 1) == '"' && theSourceCode.charAt(i + 2) == '"') {
                            i += 3;
                            break;
                        }
                        if (theCur == '\n') {
                            theOut.append('\n');
                        }
                        i++;
                    }
                    continue;
                }
                theOut.append("\"\"");
                i++;
                while (i < theLen) {
                    char theCur = theSourceCode.charAt(i);
                    if (theCur == '\\') {
                        i += (i + 1 < theLen) ? 2 : 1;
                        continue;
                    }
                    if (theCur == '"') {
                        i++;
                        break;
                    }
                    if (theCur == '\n') {
                        theOut.append('\n');
                        i++;
                        break;
                    }
                    i++;
                }
                continue;
            }
            if (c == '\'') {
                theOut.append("''");
                i++;
                while (i < theLen) {
                    char theCur = theSourceCode.charAt(i);
                    if (theCur == '\\') {
                        i += (i + 1 < theLen) ? 2 : 1;
                        continue;
                    }
                    if (theCur == '\'') {
                        i++;
                        break;
                    }
                    if (theCur == '\n') {
                        theOut.append('\n');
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

    // Generic (<...>) ve iç içe parantez içindeki virgülleri ayırıcı saymadan parametre sayar
    static int countParameters(String theParamList) {
        if (theParamList == null || theParamList.isBlank()) {
            return 0;
        }
        int theAngleDepth = 0;
        int theParenDepth = 0;
        int theBracketDepth = 0;
        int theBraceDepth = 0;
        int theCount = 0;
        boolean theHasToken = false;

        for (int i = 0; i < theParamList.length(); i++) {
            char c = theParamList.charAt(i);
            switch (c) {
                case '<' -> {
                    theAngleDepth++;
                    theHasToken = true;
                }
                case '>' -> {
                    if (theAngleDepth > 0) {
                        theAngleDepth--;
                    }
                    theHasToken = true;
                }
                case '(' -> {
                    theParenDepth++;
                    theHasToken = true;
                }
                case ')' -> {
                    if (theParenDepth > 0) {
                        theParenDepth--;
                    }
                    theHasToken = true;
                }
                case '[' -> {
                    theBracketDepth++;
                    theHasToken = true;
                }
                case ']' -> {
                    if (theBracketDepth > 0) {
                        theBracketDepth--;
                    }
                    theHasToken = true;
                }
                case '{' -> {
                    theBraceDepth++;
                    theHasToken = true;
                }
                case '}' -> {
                    if (theBraceDepth > 0) {
                        theBraceDepth--;
                    }
                    theHasToken = true;
                }
                case ',' -> {
                    if (theAngleDepth == 0 && theParenDepth == 0 && theBracketDepth == 0 && theBraceDepth == 0) {
                        if (theHasToken) {
                            theCount++;
                            theHasToken = false;
                        }
                    } else {
                        theHasToken = true;
                    }
                }
                default -> {
                    if (!Character.isWhitespace(c)) {
                        theHasToken = true;
                    }
                }
            }
        }
        if (theHasToken) {
            theCount++;
        }
        return theCount;
    }

    private boolean hasLongParameterList(String theCleanCode) {
        Matcher theCandidate = METHOD_HEADER_CANDIDATE.matcher(theCleanCode);
        while (theCandidate.find()) {
            String theName = theCandidate.group(1);
            if (NON_METHOD_KEYWORDS.contains(theName)) {
                continue;
            }
            if (isPrecededByNew(theCleanCode, theCandidate.start(1))) {
                continue;
            }
            int theOpenParen = theCandidate.end() - 1;
            int theCloseParen = findMatching(theCleanCode, theOpenParen, '(', ')');
            if (theCloseParen == -1) {
                continue;
            }
            if (!isFollowedByMethodBody(theCleanCode, theCloseParen + 1)) {
                continue;
            }
            String theParams = theCleanCode.substring(theOpenParen + 1, theCloseParen);
            if (countParameters(theParams) > 4) {
                return true;
            }
        }
        return false;
    }

    private boolean isPrecededByNew(String theText, int theIdentifierStart) {
        int i = theIdentifierStart - 1;
        while (i >= 0 && Character.isWhitespace(theText.charAt(i))) {
            i--;
        }
        if (i < 2) {
            return false;
        }
        if (theText.charAt(i) != 'w' || theText.charAt(i - 1) != 'e' || theText.charAt(i - 2) != 'n') {
            return false;
        }
        return i - 3 < 0 || !Character.isJavaIdentifierPart(theText.charAt(i - 3));
    }

    private boolean isFollowedByMethodBody(String theText, int theStartIndex) {
        int theLen = theText.length();
        int theAngleDepth = 0;
        int theParenDepth = 0;
        for (int i = theStartIndex; i < theLen; i++) {
            char c = theText.charAt(i);
            if (c == '<') {
                theAngleDepth++;
            } else if (c == '>') {
                if (theAngleDepth > 0) {
                    theAngleDepth--;
                }
            } else if (c == '(') {
                theParenDepth++;
            } else if (c == ')') {
                if (theParenDepth == 0) {
                    return false;
                }
                theParenDepth--;
            } else if (c == '{') {
                if (theAngleDepth == 0 && theParenDepth == 0) {
                    return true;
                }
            } else if (c == ';' || c == '}' || c == '=') {
                return false;
            }
        }
        return false;
    }

    private int countNonBlankLines(String[] theLines) {
        int theCount = 0;
        for (String theLine : theLines) {
            if (!theLine.isBlank()) {
                theCount++;
            }
        }
        return theCount;
    }

    private int countPatternMatches(Pattern thePattern, String theText) {
        int theCount = 0;
        Matcher theMatcher = thePattern.matcher(theText);
        while (theMatcher.find()) {
            theCount++;
        }
        return theCount;
    }

    // Süslü parantez derinliğinin en fazla kaç olduğunu bulur (metot gövdesi 1 sayılır)
    private int maxNestingDepth(String theSourceCode) {
        int theDepth = 0;
        int theMax = 0;
        for (char c : theSourceCode.toCharArray()) {
            if (c == '{') {
                theDepth++;
                theMax = Math.max(theMax, theDepth);
            } else if (c == '}') {
                theDepth--;
            }
        }
        return theMax - 1;
    }

    // Döngü gövdelerinin açılış '{' konumlarını bulur.
    // Sadece başlığın ')' karakterinden hemen sonra '{' gelen döngüler sayılır (süslü parantezsiz döngü başka bloğu kapmaz).
    private Set<Integer> findLoopBodyBraces(String theSourceCode) {
        Set<Integer> theLoopBraces = new HashSet<>();
        Matcher theLoopMatcher = LOOP.matcher(theSourceCode);
        while (theLoopMatcher.find()) {
            int theClose = findMatching(theSourceCode, theLoopMatcher.end() - 1, '(', ')');
            if (theClose == -1) {
                continue;
            }
            int theNext = theClose + 1;
            while (theNext < theSourceCode.length() && Character.isWhitespace(theSourceCode.charAt(theNext))) {
                theNext++;
            }
            if (theNext < theSourceCode.length() && theSourceCode.charAt(theNext) == '{') {
                theLoopBraces.add(theNext);
            }
        }
        return theLoopBraces;
    }

    // N+1: veritabanı çağrısı bir döngü gövdesinin İÇİNDE mi?
    private boolean hasDbCallInsideLoop(String theSourceCode, Set<Integer> theLoopBraces) {
        for (int theOpen : theLoopBraces) {
            int theClose = findMatching(theSourceCode, theOpen, '{', '}');
            String theBody = theSourceCode.substring(theOpen, theClose == -1 ? theSourceCode.length() : theClose);
            if (DB_CALL_IN_CODE.matcher(theBody).find()) {
                return true;
            }
        }
        return false;
    }

    // theOpenIndex'teki açılış karakterinin kapanışını bulur; yoksa -1
    private int findMatching(String theText, int theOpenIndex, char theOpen, char theClose) {
        int theDepth = 0;
        for (int i = theOpenIndex; i < theText.length(); i++) {
            char c = theText.charAt(i);
            if (c == theOpen) {
                theDepth++;
            } else if (c == theClose && --theDepth == 0) {
                return i;
            }
        }
        return -1;
    }

    // İç içe döngü sayısını kabaca tahmin eder (Big-O tahmini için)
    private int maxLoopDepth(String theSourceCode, Set<Integer> theLoopBraces) {
        int theDepth = 0;
        int theMax = 0;
        List<Boolean> theStack = new ArrayList<>();
        for (int i = 0; i < theSourceCode.length(); i++) {
            char c = theSourceCode.charAt(i);
            if (c == '{') {
                boolean theIsLoop = theLoopBraces.contains(i);
                theStack.add(theIsLoop);
                if (theIsLoop) {
                    theDepth++;
                    theMax = Math.max(theMax, theDepth);
                }
            } else if (c == '}' && !theStack.isEmpty()) {
                if (theStack.remove(theStack.size() - 1)) {
                    theDepth--;
                }
            }
        }
        return theMax;
    }

    private boolean hasDuplicatedLines(String[] theLines) {
        Set<String> theSeen = new HashSet<>();
        for (String theLine : theLines) {
            String theTrimmed = theLine.trim();
            if (theTrimmed.length() > 25 && !theSeen.add(theTrimmed)) {
                return true;
            }
        }
        return false;
    }
}
