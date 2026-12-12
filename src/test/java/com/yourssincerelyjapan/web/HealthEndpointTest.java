package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.EmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The health check used by Docker and the uptime workflow. */
@SpringBootTest
@AutoConfigureMockMvc
class HealthEndpointTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private EmailService emailService;

    @Test
    void healthIsPublicAndSaysOnlyUp() throws Exception {
        this.mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}", org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void noOtherActuatorEndpointIsExposed() throws Exception {
        for (String path : new String[]{"/actuator/env", "/actuator/beans", "/actuator/info", "/actuator/metrics"}) {
            // Not exposed: anonymous visitors are sent to sign in, and signed-in users would get 404.
            this.mockMvc.perform(get(path)).andExpect(redirectedUrl("/users/login"));
        }
        this.mockMvc.perform(get("/actuator/env").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("admin@test.bg").roles("ADMIN", "USER")))
                .andExpect(status().isNotFound());
    }
}
