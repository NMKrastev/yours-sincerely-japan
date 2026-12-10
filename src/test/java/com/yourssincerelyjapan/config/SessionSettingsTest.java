package com.yourssincerelyjapan.config;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SessionSettingsTest {

    private static final String PASSWORD = "Session123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User user;

    @BeforeEach
    void createUser() {
        this.user = this.userRepository.save(User.builder()
                .email("session-" + UUID.randomUUID() + "@test.bg")
                .fullName("Session User")
                .password(this.passwordEncoder.encode(PASSWORD))
                .enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }

    @AfterEach
    void deleteUser() {
        this.userRepository.delete(this.user);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/about", "/categories/all", "/categories/travel"})
    void anonymousPageViewsDoNotCreateASession(String url) throws Exception {
        final MvcResult result = this.mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("name=\"_csrf\"");
    }

    @Test
    void signingInOnASecondDeviceKeepsTheFirstSignedIn() throws Exception {
        final MockHttpSession laptop = signIn();
        final MockHttpSession phone = signIn();

        this.mockMvc.perform(get("/users/profile").session(phone))
                .andExpect(status().isOk());
        this.mockMvc.perform(get("/users/profile").session(laptop))
                .andExpect(status().isOk());
    }

    private MockHttpSession signIn() throws Exception {
        final MvcResult result = this.mockMvc.perform(formLogin("/users/login")
                        .userParameter("email")
                        .user(this.user.getEmail())
                        .password(PASSWORD))
                .andExpect(redirectedUrl("/"))
                .andReturn();

        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
