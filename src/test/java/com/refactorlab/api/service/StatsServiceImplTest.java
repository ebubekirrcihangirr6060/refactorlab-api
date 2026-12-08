package com.refactorlab.api.service;

import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dto.StatsResponse;
import com.refactorlab.api.entity.ReviewStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatsServiceImplTest {

    @Mock
    CodeSnippetDAO snippetDao;
    @Mock
    AnalysisResultDAO analysisDao;

    StatsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new StatsServiceImpl(snippetDao, analysisDao);
    }

    @Test
    void computesTotalsByLanguageComplexityReviewStatusAndTop5Smells() {
        Map<String, Long> langMap = new LinkedHashMap<>();
        langMap.put("JAVA", 4L);
        langMap.put("SQL", 3L);
        when(snippetDao.countByLanguage()).thenReturn(langMap);

        Map<String, Long> complexityMap = new LinkedHashMap<>();
        complexityMap.put("HIGH", 5L);
        complexityMap.put("LOW", 2L);
        when(snippetDao.countByComplexityLevel()).thenReturn(complexityMap);

        Map<ReviewStatus, Long> statusMap = new EnumMap<>(ReviewStatus.class);
        statusMap.put(ReviewStatus.PENDING, 3L);
        statusMap.put(ReviewStatus.APPROVED, 2L);
        when(analysisDao.countByReviewStatus()).thenReturn(statusMap);

        when(analysisDao.findAllDetectedSmells()).thenReturn(Arrays.asList(
                "Long Method, Magic Number, N+1 Query",
                "  Magic Number , Select Star ",
                "Select Star, Swallowed Exception",
                "Duplicated Code, Or Chain",
                "No obvious smell",
                "no obvious smell,  , ",
                null,
                "Magic Number, Long Method, N+1 Query, Select Star"
        ));

        StatsResponse stats = service.getStats();

        assertThat(stats.totalSnippets()).isEqualTo(7L);
        assertThat(stats.totalAnalyses()).isEqualTo(5L);
        assertThat(stats.snippetsByLanguage()).containsEntry("JAVA", 4L).containsEntry("SQL", 3L);
        assertThat(stats.snippetsByComplexityLevel()).containsEntry("HIGH", 5L).containsEntry("LOW", 2L);
        assertThat(stats.analysesByReviewStatus())
                .containsEntry("PENDING", 3L)
                .containsEntry("APPROVED", 2L)
                .containsEntry("REJECTED", 0L);

        assertThat(stats.topDetectedSmells()).hasSize(5);
        assertThat(stats.topDetectedSmells().get(0)).isEqualTo(new StatsResponse.SmellCount("Magic Number", 3L));
        assertThat(stats.topDetectedSmells().get(1)).isEqualTo(new StatsResponse.SmellCount("Select Star", 3L));
        assertThat(stats.topDetectedSmells().get(2)).isEqualTo(new StatsResponse.SmellCount("Long Method", 2L));
        assertThat(stats.topDetectedSmells().get(3)).isEqualTo(new StatsResponse.SmellCount("N+1 Query", 2L));
        assertThat(stats.topDetectedSmells().get(4)).isEqualTo(new StatsResponse.SmellCount("Duplicated Code", 1L));
    }

    @Test
    void handlesEmptyDataGracefully() {
        when(snippetDao.countByLanguage()).thenReturn(Map.of());
        when(snippetDao.countByComplexityLevel()).thenReturn(Map.of());
        when(analysisDao.countByReviewStatus()).thenReturn(Map.of());
        when(analysisDao.findAllDetectedSmells()).thenReturn(List.of());

        StatsResponse stats = service.getStats();

        assertThat(stats.totalSnippets()).isZero();
        assertThat(stats.totalAnalyses()).isZero();
        assertThat(stats.snippetsByLanguage()).isEmpty();
        assertThat(stats.snippetsByComplexityLevel()).isEmpty();
        assertThat(stats.analysesByReviewStatus())
                .containsEntry("PENDING", 0L)
                .containsEntry("APPROVED", 0L)
                .containsEntry("REJECTED", 0L);
        assertThat(stats.topDetectedSmells()).isEmpty();
    }
}
