package com.refactorlab.api.service;

import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.rest.InvalidRequestException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefactoringRuleServiceImplTest {

    @Mock
    RefactoringRuleDAO dao;

    RefactoringRuleServiceImpl service;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        service = new RefactoringRuleServiceImpl(dao, JsonMapper.builder().build(), validator);
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 10",
            "0, 0",
            "0, 101"
    })
    void findPageRejectsInvalidPageAndSize(int page, int size) {
        assertThatThrownBy(() -> service.findPage(page, size, null))
                .isInstanceOf(InvalidRequestException.class);
        verify(dao, never()).count(any());
        verify(dao, never()).findPage(any(), anyInt(), anyInt());
    }

    @Test
    void findPageRejectsHugeOffset() {
        assertThatThrownBy(() -> service.findPage(Integer.MAX_VALUE, 100, null))
                .isInstanceOf(InvalidRequestException.class);
        verify(dao, never()).count(any());
        verify(dao, never()).findPage(any(), anyInt(), anyInt());
    }

    @Test
    void findPageTrimsCategoryAndComputesTotalPages() {
        RefactoringRule rule = new RefactoringRule("Long Method", "Bloaters", "Extract Method", "desc");
        rule.setId(1);
        when(dao.count("Bloaters")).thenReturn(25L);
        when(dao.findPage("Bloaters", 10, 10)).thenReturn(List.of(rule));

        PageResponse<RefactoringRule> page = service.findPage(1, 10, " Bloaters ");

        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(10);
        assertThat(page.totalElements()).isEqualTo(25L);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.content()).containsExactly(rule);
        verify(dao).count(eq("Bloaters"));
        verify(dao).findPage(eq("Bloaters"), eq(10), eq(10));
    }

    @Test
    void findPageWithBlankCategoryPassesNullAndReturnsZeroPagesWhenEmpty() {
        when(dao.count(null)).thenReturn(0L);
        when(dao.findPage(null, 0, 10)).thenReturn(List.of());

        PageResponse<RefactoringRule> page = service.findPage(0, 10, "  ");

        assertThat(page.totalPages()).isZero();
        assertThat(page.content()).isEmpty();
        verify(dao).count(isNull());
        verify(dao).findPage(isNull(), eq(0), eq(10));
    }

    @Test
    void duplicateSmellNameThrowsConflictWithoutId() {
        RefactoringRule existing = new RefactoringRule("Long Method", "Bloaters", "Extract Method", "desc");
        existing.setId(41);
        when(dao.findBySmellName("Long Method")).thenReturn(existing);

        assertThatThrownBy(() -> service.save(new RefactoringRule("Long Method", "c", "t", null)))
                .isInstanceOf(com.refactorlab.api.rest.DuplicateSmellNameException.class)
                .hasMessageNotContaining("41");
    }

    @Test
    void patchRejectsUnknownField() {
        assertThatThrownBy(() -> service.patch(1, java.util.Map.of("foo", "bar")))
                .isInstanceOf(InvalidRequestException.class);
        verify(dao, never()).update(any());
    }
}
