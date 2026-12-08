package com.refactorlab.api.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.service.CodeSnippetService;
import com.refactorlab.api.service.RefactoringRuleService;
import com.refactorlab.api.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock
    UserService userService;
    @Mock
    RefactoringRuleDAO ruleDao;
    @Mock
    RefactoringRuleService ruleService;
    @Mock
    CodeSnippetService snippetService;

    private Logger initializerLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        initializerLogger = (Logger) LoggerFactory.getLogger(DataInitializer.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        initializerLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        initializerLogger.detachAppender(logAppender);
        logAppender.stop();
    }

    private void stubExistingRulesAndSnippets() {
        when(ruleDao.count()).thenReturn(1L);
        when(snippetService.findAll()).thenReturn(List.of(new CodeSnippet()));
    }

    @Test
    void seedsDemoUsersWhenDemoSeedingEnabled() throws Exception {
        stubExistingRulesAndSnippets();
        DataInitializer initializer = new DataInitializer(true, "", "");

        initializer.seedData(userService, ruleDao, ruleService, snippetService).run();

        verify(userService).createUserIfMissing("viewer", "test123", "ROLE_VIEWER");
        verify(userService).createUserIfMissing("developer", "test123", "ROLE_VIEWER", "ROLE_DEVELOPER");
        verify(userService).createUserIfMissing("reviewer", "test123", "ROLE_VIEWER", "ROLE_DEVELOPER", "ROLE_REVIEWER");
        verifyNoMoreInteractions(userService);
    }

    @Test
    void createsSingleReviewerWhenDemoSeedingDisabledAndAdminCredentialsSet() throws Exception {
        stubExistingRulesAndSnippets();
        DataInitializer initializer = new DataInitializer(false, " prod-admin ", "s3cr3t-pass!");

        initializer.seedData(userService, ruleDao, ruleService, snippetService).run();

        verify(userService).createUserIfMissing(
                "prod-admin",
                "s3cr3t-pass!",
                "ROLE_VIEWER", "ROLE_DEVELOPER", "ROLE_REVIEWER");
        verifyNoMoreInteractions(userService);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.WARN);
        assertThat(logAppender.list).noneMatch(event -> event.getFormattedMessage().contains("s3cr3t-pass!"));
    }

    static Stream<Arguments> incompleteAdminCredentials() {
        return Stream.of(
                Arguments.of("", ""),
                Arguments.of(null, null),
                Arguments.of("admin", ""),
                Arguments.of("admin", "   "),
                Arguments.of("", "s3cr3t-pass!"),
                Arguments.of("   ", "s3cr3t-pass!")
        );
    }

    @ParameterizedTest
    @MethodSource("incompleteAdminCredentials")
    void createsNoUserAndLogsWarningWhenAdminCredentialsIncomplete(String username, String password) throws Exception {
        stubExistingRulesAndSnippets();
        DataInitializer initializer = new DataInitializer(false, username, password);

        initializer.seedData(userService, ruleDao, ruleService, snippetService).run();

        verifyNoInteractions(userService);
        assertThat(logAppender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertThat(logAppender.list).noneMatch(event -> event.getFormattedMessage().contains("s3cr3t-pass!"));
    }

    @Test
    void devAndProdPropertiesDefineExpectedSecurityDefaults() throws IOException {
        Properties baseProps = loadClasspathProperties("application.properties");
        Properties devProps = loadClasspathProperties("application-dev.properties");
        Properties prodProps = loadClasspathProperties("application-prod.properties");

        assertThat(baseProps.getProperty("logging.pattern.console")).contains("%X{requestId");

        assertThat(devProps.getProperty("refactorlab.seed.demo-users")).isEqualTo("true");

        assertThat(prodProps.getProperty("refactorlab.seed.demo-users")).isEqualTo("false");
        assertThat(prodProps.getProperty("springdoc.api-docs.enabled")).isEqualTo("false");
        assertThat(prodProps.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("false");
        assertThat(prodProps.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health,info,metrics");
        assertThat(prodProps.getProperty("management.endpoint.health.show-details")).isEqualTo("never");
        assertThat(prodProps.getProperty("management.endpoint.health.probes.enabled")).isEqualTo("true");
        assertThat(prodProps.getProperty("logging.structured.format.console")).isEqualTo("ecs");
    }

    private static Properties loadClasspathProperties(String resourceName) throws IOException {
        Properties props = new Properties();
        try (InputStream in = DataInitializerTest.class.getClassLoader().getResourceAsStream(resourceName)) {
            assertThat(in).as(resourceName).isNotNull();
            props.load(in);
        }
        return props;
    }
}
