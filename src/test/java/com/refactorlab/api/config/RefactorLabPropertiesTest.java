package com.refactorlab.api.config;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RefactorLabPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void applicationPropertiesBindsCleanlyAndPassesValidation() throws IOException {
        Properties raw = new Properties();
        try (InputStream in = RefactorLabPropertiesTest.class.getClassLoader().getResourceAsStream("application.properties")) {
            assertThat(in).isNotNull();
            raw.load(in);
        }

        MockEnvironment env = new MockEnvironment();
        raw.forEach((k, v) -> env.setProperty(String.valueOf(k), String.valueOf(v)));
        ConfigurationPropertySources.attach(env);

        RefactorLabProperties props = Binder.get(env).bindOrCreate("refactorlab", RefactorLabProperties.class);

        assertThat(props.analysis().maxCodeLength()).isEqualTo(10000);
        assertThat(props.ai().maxContextRules()).isEqualTo(5);
        assertThat(props.ai().maxOutputTokens()).isEqualTo(1500);
        assertThat(props.ai().timeoutSeconds()).isEqualTo(20L);
        assertThat(props.ai().cacheTtlMinutes()).isEqualTo(60L);
        assertThat(validator.validate(props)).isEmpty();
    }

    @Test
    void defaultsAreAppliedWhenOmitted() {
        MockEnvironment env = new MockEnvironment();
        ConfigurationPropertySources.attach(env);

        RefactorLabProperties props = Binder.get(env).bindOrCreate("refactorlab", RefactorLabProperties.class);

        assertThat(props.analysis().maxCodeLength()).isEqualTo(10000);
        assertThat(props.ai().maxContextRules()).isEqualTo(5);
        assertThat(props.ai().maxOutputTokens()).isEqualTo(1500);
        assertThat(props.ai().timeoutSeconds()).isEqualTo(20L);
        assertThat(props.ai().cacheTtlMinutes()).isEqualTo(60L);
        assertThat(validator.validate(props)).isEmpty();
    }

    @Test
    void rejectsOutOfRangeAndNullProperties() {
        RefactorLabProperties badMaxLength = new RefactorLabProperties(
                new RefactorLabProperties.Analysis(0),
                new RefactorLabProperties.Ai(5, 1500, 20, 60)
        );
        RefactorLabProperties badAi = new RefactorLabProperties(
                new RefactorLabProperties.Analysis(10000),
                new RefactorLabProperties.Ai(-1, 0, 0, -5)
        );
        RefactorLabProperties nullNested = new RefactorLabProperties(null, null);

        Set<ConstraintViolation<RefactorLabProperties>> maxLengthViolations = validator.validate(badMaxLength);
        Set<ConstraintViolation<RefactorLabProperties>> aiViolations = validator.validate(badAi);
        Set<ConstraintViolation<RefactorLabProperties>> nullViolations = validator.validate(nullNested);

        assertThat(maxLengthViolations).isNotEmpty();
        assertThat(aiViolations).hasSize(4);
        assertThat(nullViolations).hasSize(2);
    }
}
