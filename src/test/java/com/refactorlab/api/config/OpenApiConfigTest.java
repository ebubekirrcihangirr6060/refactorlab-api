package com.refactorlab.api.config;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenApiConfigTest {

    @Test
    @SuppressWarnings("unchecked")
    void usesBuildPropertiesVersionWhenAvailable() {
        Properties props = new Properties();
        props.setProperty("version", "0.0.1-SNAPSHOT");
        BuildProperties buildProperties = new BuildProperties(props);
        ObjectProvider<BuildProperties> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(buildProperties);

        OpenAPI openApi = new OpenApiConfig(provider).refactorLabOpenApi();

        assertThat(openApi.getInfo().getVersion()).isEqualTo("0.0.1-SNAPSHOT");
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToDefaultVersionWhenBuildPropertiesMissingOrBlank() {
        ObjectProvider<BuildProperties> missingProvider = mock(ObjectProvider.class);
        when(missingProvider.getIfAvailable()).thenReturn(null);
        assertThat(new OpenApiConfig(missingProvider).refactorLabOpenApi().getInfo().getVersion())
                .isEqualTo("1.0.0");

        Properties blankProps = new Properties();
        blankProps.setProperty("version", "   ");
        ObjectProvider<BuildProperties> blankProvider = mock(ObjectProvider.class);
        when(blankProvider.getIfAvailable()).thenReturn(new BuildProperties(blankProps));
        assertThat(new OpenApiConfig(blankProvider).refactorLabOpenApi().getInfo().getVersion())
                .isEqualTo("1.0.0");
    }
}
