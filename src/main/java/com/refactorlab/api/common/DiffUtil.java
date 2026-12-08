package com.refactorlab.api.common;

import java.util.ArrayList;
import java.util.List;

/**
 * İki metin arasında satır tabanlı unified diff üreten yardımcı sınıf.
 */
public final class DiffUtil {

    private static final int DEFAULT_CONTEXT_LINES = 3;
    private static final long MAX_DP_CELLS = 2_000_000L;

    private DiffUtil() {
    }

    public static String unifiedDiff(String before, String after) {
        return unifiedDiff(before, after, "before", "after", DEFAULT_CONTEXT_LINES);
    }

    public static String unifiedDiff(String before, String after,
                                     String beforeLabel, String afterLabel,
                                     int contextLines) {
        if (before == null || after == null) {
            return "";
        }
        List<String> beforeLines = before.lines().toList();
        List<String> afterLines = after.lines().toList();
        if (beforeLines.equals(afterLines)) {
            return "";
        }

        List<DiffLine> ops = computeEditScript(beforeLines, afterLines);
        List<int[]> hunks = buildHunks(ops, Math.max(0, contextLines));
        if (hunks.isEmpty()) {
            return "";
        }

        String safeBeforeLabel = (beforeLabel == null || beforeLabel.isBlank()) ? "before" : beforeLabel;
        String safeAfterLabel = (afterLabel == null || afterLabel.isBlank()) ? "after" : afterLabel;

        List<String> output = new ArrayList<>();
        output.add("--- " + safeBeforeLabel);
        output.add("+++ " + safeAfterLabel);

        for (int[] hunk : hunks) {
            int start = hunk[0];
            int end = hunk[1];

            int oldCount = 0;
            int newCount = 0;
            int oldStart = -1;
            int newStart = -1;

            for (int k = start; k <= end; k++) {
                DiffLine line = ops.get(k);
                if (line.op() != '+') {
                    if (oldStart == -1) {
                        oldStart = line.beforeLineNo();
                    }
                    oldCount++;
                }
                if (line.op() != '-') {
                    if (newStart == -1) {
                        newStart = line.afterLineNo();
                    }
                    newCount++;
                }
            }

            if (oldCount == 0) {
                oldStart = ops.get(start).beforeLineNo() - 1;
            }
            if (newCount == 0) {
                newStart = ops.get(start).afterLineNo() - 1;
            }

            output.add("@@ -" + oldStart + "," + oldCount + " +" + newStart + "," + newCount + " @@");
            for (int k = start; k <= end; k++) {
                DiffLine line = ops.get(k);
                output.add(line.op() + line.text());
            }
        }

        return String.join("\n", output);
    }

    private static List<DiffLine> computeEditScript(List<String> beforeLines, List<String> afterLines) {
        int m = beforeLines.size();
        int n = afterLines.size();

        if ((long) m * n > MAX_DP_CELLS) {
            List<DiffLine> fallback = new ArrayList<>(m + n);
            for (int i = 0; i < m; i++) {
                fallback.add(new DiffLine('-', beforeLines.get(i), i + 1, 1));
            }
            for (int j = 0; j < n; j++) {
                fallback.add(new DiffLine('+', afterLines.get(j), m + 1, j + 1));
            }
            return fallback;
        }

        int[][] dp = new int[m + 1][n + 1];
        for (int i = m - 1; i >= 0; i--) {
            String left = beforeLines.get(i);
            for (int j = n - 1; j >= 0; j--) {
                if (left.equals(afterLines.get(j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        List<DiffLine> ops = new ArrayList<>(m + n);
        int i = 0;
        int j = 0;
        while (i < m && j < n) {
            if (beforeLines.get(i).equals(afterLines.get(j))) {
                ops.add(new DiffLine(' ', beforeLines.get(i), i + 1, j + 1));
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                ops.add(new DiffLine('-', beforeLines.get(i), i + 1, j + 1));
                i++;
            } else {
                ops.add(new DiffLine('+', afterLines.get(j), i + 1, j + 1));
                j++;
            }
        }
        while (i < m) {
            ops.add(new DiffLine('-', beforeLines.get(i), i + 1, j + 1));
            i++;
        }
        while (j < n) {
            ops.add(new DiffLine('+', afterLines.get(j), i + 1, j + 1));
            j++;
        }
        return ops;
    }

    private static List<int[]> buildHunks(List<DiffLine> ops, int contextLines) {
        List<int[]> hunks = new ArrayList<>();
        int lastIndex = ops.size() - 1;
        int currentStart = -1;
        int currentEnd = -1;

        for (int k = 0; k < ops.size(); k++) {
            if (ops.get(k).op() == ' ') {
                continue;
            }
            int hunkStart = Math.max(0, k - contextLines);
            int hunkEnd = Math.min(lastIndex, k + contextLines);
            if (currentStart == -1) {
                currentStart = hunkStart;
                currentEnd = hunkEnd;
            } else if (hunkStart <= currentEnd + 1) {
                currentEnd = Math.max(currentEnd, hunkEnd);
            } else {
                hunks.add(new int[]{currentStart, currentEnd});
                currentStart = hunkStart;
                currentEnd = hunkEnd;
            }
        }
        if (currentStart != -1) {
            hunks.add(new int[]{currentStart, currentEnd});
        }
        return hunks;
    }

    private record DiffLine(char op, String text, int beforeLineNo, int afterLineNo) {
    }
}
