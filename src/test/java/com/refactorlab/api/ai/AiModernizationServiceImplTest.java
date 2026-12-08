package com.refactorlab.api.ai;

import com.refactorlab.api.common.JavaCodeSmellEngine;
import com.refactorlab.api.common.RefactoringCatalog;
import com.refactorlab.api.common.SqlQuerySmellEngine;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.rest.CodeSnippetNotFoundException;
import com.refactorlab.api.service.CodeSnippetService;
import com.refactorlab.api.service.RefactoringRuleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiModernizationServiceImplTest {

    @Mock
    CodeSnippetService codeSnippetService;
    @Mock
    RefactoringRuleService refactoringRuleService;
    @Mock
    ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;

    AiModernizationServiceImpl service;

    @BeforeEach
    void setUp() {
        RefactoringCatalog catalog = new RefactoringCatalog();
        catalog.loadCatalog();
        lenient().when(refactoringRuleService.findAll()).thenReturn(List.of());
        service = new AiModernizationServiceImpl(
                codeSnippetService,
                new JavaCodeSmellEngine(),
                new SqlQuerySmellEngine(),
                catalog,
                refactoringRuleService,
                chatClientBuilderProvider,
                5,
                "gemini-2.5-flash"
        );
    }

    private CodeSnippet snippet(int id, String language, String code) {
        CodeSnippet s = new CodeSnippet("Test", language, code, "MEDIUM", null);
        s.setId(id);
        when(codeSnippetService.findById(id)).thenReturn(s);
        return s;
    }

    @Test
    void whenChatClientUnavailable_fallsBackToRuleBasedResult() {
        snippet(1, "SQL", "SELECT * FROM customer WHERE id = 1");
        RefactoringRule rule = new RefactoringRule(
                "Select Star",
                "SQL",
                "Select Only Needed Columns",
                "Yalnızca gerekli kolonları seçin",
                "SELECT id, name FROM customer WHERE id = 1;"
        );
        when(refactoringRuleService.findAll()).thenReturn(List.of(rule));
        when(chatClientBuilderProvider.getIfAvailable()).thenReturn(null);

        AiModernizationResponse response = service.modernize(1);

        assertThat(response.snippetId()).isEqualTo(1);
        assertThat(response.aiUsed()).isFalse();
        assertThat(response.detectedSmells()).contains("Select Star");
        assertThat(response.modernizedCode()).isNotBlank().contains("SELECT id, name");
        assertThat(response.retrievedContext())
                .isNotEmpty()
                .anySatisfy(ctx -> assertThat(ctx).contains("Koku:", "Teknik:", "Ornek:"));
    }

    @Test
    void whenChatClientAvailable_returnsAiResult() {
        snippet(2, "SQL", "SELECT * FROM customer WHERE id = 1");
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClientBuilderProvider.getIfAvailable()).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);
        when(chatClient.prompt().system(anyString()).user(anyString()).call().entity(LlmModernization.class))
                .thenReturn(new LlmModernization(
                        "SELECT id, name FROM customer WHERE id = 1;",
                        "Yalnızca gerekli kolonlar seçildi.",
                        "O(log n)"
                ));

        AiModernizationResponse response = service.modernize(2);

        assertThat(response.snippetId()).isEqualTo(2);
        assertThat(response.aiUsed()).isTrue();
        assertThat(response.model()).isEqualTo("gemini-2.5-flash");
        assertThat(response.modernizedCode()).isEqualTo("SELECT id, name FROM customer WHERE id = 1;");
        assertThat(response.explanation()).isEqualTo("Yalnızca gerekli kolonlar seçildi.");
        assertThat(response.complexityAfter()).isEqualTo("O(log n)");
    }

    @Test
    void whenSnippetNotFound_throwsCodeSnippetNotFoundException() {
        when(codeSnippetService.findById(99)).thenReturn(null);

        assertThatThrownBy(() -> service.modernize(99))
                .isInstanceOf(CodeSnippetNotFoundException.class);
    }

    @Test
    void whenChatClientThrows_fallsBackGracefullyWithExceptionClassOnly() {
        snippet(3, "SQL", "SELECT * FROM customer WHERE id = 1");
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClientBuilderProvider.getIfAvailable()).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);
        when(chatClient.prompt().system(anyString()).user(anyString()).call().entity(LlmModernization.class))
                .thenThrow(new IllegalStateException("secret-api-detail"));

        AiModernizationResponse response = service.modernize(3);

        assertThat(response.aiUsed()).isFalse();
        assertThat(response.modernizedCode()).isNotBlank();
        assertThat(response.explanation())
                .contains("IllegalStateException")
                .doesNotContain("secret-api-detail");
    }
}
