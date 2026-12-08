package com.refactorlab.api.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DiffUtilTest {

    @Test
    void returnsEmptyWhenNullOrIdentical() {
        assertThat(DiffUtil.unifiedDiff(null, "a")).isEmpty();
        assertThat(DiffUtil.unifiedDiff("a", null)).isEmpty();
        assertThat(DiffUtil.unifiedDiff("line1\nline2", "line1\nline2")).isEmpty();
        assertThat(DiffUtil.unifiedDiff("line1\r\nline2", "line1\nline2")).isEmpty();
    }

    @Test
    void producesUnifiedDiffForSingleLineModification() {
        String diff = DiffUtil.unifiedDiff(
                "SELECT * FROM customer WHERE id = 1;",
                "SELECT id, name FROM customer WHERE id = 1;"
        );

        assertThat(diff).isEqualTo(String.join("\n",
                "--- before",
                "+++ after",
                "@@ -1,1 +1,1 @@",
                "-SELECT * FROM customer WHERE id = 1;",
                "+SELECT id, name FROM customer WHERE id = 1;"
        ));
    }

    @Test
    void handlesEmptyBeforeAndEmptyAfter() {
        String added = DiffUtil.unifiedDiff("", "line1\nline2");
        assertThat(added).contains("@@ -0,0 +1,2 @@")
                .contains("+line1")
                .contains("+line2");

        String removed = DiffUtil.unifiedDiff("line1\nline2", "");
        assertThat(removed).contains("@@ -1,2 +0,0 @@")
                .contains("-line1")
                .contains("-line2");
    }

    @Test
    void splitsDistantChangesIntoSeparateHunksWithContextLines() {
        String before = String.join("\n",
                "line1", "line2", "line3", "line4", "line5",
                "line6", "line7", "line8", "line9", "line10",
                "line11", "line12");
        String after = String.join("\n",
                "line1-changed", "line2", "line3", "line4", "line5",
                "line6", "line7", "line8", "line9", "line10",
                "line11", "line12-changed");

        String diff = DiffUtil.unifiedDiff(before, after, "orig.java", "mod.java", 2);

        assertThat(diff).startsWith("--- orig.java\n+++ mod.java\n");
        assertThat(diff).contains("@@ -1,3 +1,3 @@");
        assertThat(diff).contains("@@ -10,3 +10,3 @@");
        assertThat(diff).contains("-line1\n+line1-changed\n line2\n line3");
        assertThat(diff).contains(" line10\n line11\n-line12\n+line12-changed");
    }
}
