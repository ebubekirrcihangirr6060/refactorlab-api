package com.refactorlab.api.security;

import com.refactorlab.api.rest.StatsRestController;
import com.refactorlab.api.service.StatsService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Actuator uçları dilim testinde yüklenmez: güvenlik geçilirse 404 döner
@WebMvcTest(StatsRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class ActuatorSecurityTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    StatsService statsService;
    @MockitoBean
    DataSource dataSource;

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/env", "/actuator/beans", "/actuator/mappings", "/actuator/metrics"})
    void managementEndpointsAreReviewerOnly(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).with(user("viewer").roles("VIEWER"))).andExpect(status().isForbidden());
        mvc.perform(get(path).with(user("developer").roles("DEVELOPER", "VIEWER"))).andExpect(status().isForbidden());
        mvc.perform(get(path).with(user("reviewer").roles("REVIEWER"))).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/health/readiness", "/actuator/info"})
    void healthAndInfoArePublic(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }
}
