package com.yourssincerelyjapan.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(MockitoExtension.class)
class UserLoginControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetUserLogin() throws Exception {

        this.mockMvc.perform(
                MockMvcRequestBuilders
                        .get("/users/login")
        ).andExpect(status().is2xxSuccessful())
                .andExpect(view().name("login"))
                .andExpect(content().string(matchesPattern("(?s).*id=\"email\"[^>]*autofocus.*")));

    }

    @Test
    void theEmailStaysAfterAWrongPassword() throws Exception {
        this.mockMvc.perform(post("/users/login-error").param("email", "some\"one@test.bg").param("password", "Wrong#123").with(csrf()))
                .andExpect(content().string(containsString("value=\"some&quot;one@test.bg\"")))
                .andExpect(content().string(not(containsString("Wrong#123"))))
                .andExpect(content().string(matchesPattern("(?s).*id=\"password\"[^>]*autofocus.*")));
    }
}