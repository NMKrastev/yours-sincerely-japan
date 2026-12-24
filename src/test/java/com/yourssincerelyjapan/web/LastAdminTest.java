package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The site must always keep an admin who can sign in. Everything here is undone after each test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LastAdminTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;

    @MockitoBean private EmailService emailService;

    private Long admin;
    private Long member;
    private User last;

    @BeforeEach
    void onlyOneAdmin() {
        this.admin = this.userRoleRepository.findByName(UserRoleEnum.ADMIN).get(0).getId();
        this.member = this.userRoleRepository.findByName(UserRoleEnum.USER).get(0).getId();
        this.userRepository.findAll().forEach(user -> user.setRoles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))));
        this.last = saveAdmin();
    }

    private User saveAdmin() {
        return this.userRepository.saveAndFlush(User.builder().email("admin-" + UUID.randomUUID() + "@test.bg").fullName("Admin")
                .password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.ADMIN))).build());
    }

    private ResultActions edit(boolean enabled, Long role) throws Exception {
        return this.mockMvc.perform(post("/admin/users/edit/" + this.last.getId()).param("_method", "PATCH")
                .param("fullName", "New name").param("email", this.last.getEmail()).param("enabled", String.valueOf(enabled))
                .param("selectedRoles", role.toString())
                .with(user(this.last.getEmail()).roles("ADMIN")).with(csrf()));
    }

    @Test
    void theLastAdminCanChangeTheirNameButNotGiveUpTheRoleOrTheAccount() throws Exception {
        edit(true, this.member).andExpect(status().isOk())
                .andExpect(content().string(containsString("The site needs at least one admin")));
        edit(false, this.admin).andExpect(status().isOk())
                .andExpect(content().string(containsString("The site needs at least one admin")));
        assertThat(this.last.getFullName()).isEqualTo("Admin");
        assertThat(this.last.isEnabled()).isTrue();

        edit(true, this.admin).andExpect(redirectedUrl("/admin/users/all"));
        assertThat(this.last.getFullName()).isEqualTo("New name");
    }

    @Test
    void onlyAnotherAdminWhoCanSignInCounts() throws Exception {
        final User other = saveAdmin();
        other.setEnabled(false);
        edit(true, this.member).andExpect(status().isOk());
        other.setEnabled(true);
        other.setBlockedOn(LocalDateTime.now());
        edit(true, this.member).andExpect(status().isOk());

        other.setBlockedOn(null);
        edit(true, this.member).andExpect(redirectedUrl("/admin/users/all"));
        assertThat(this.last.getRoles()).extracting("name").containsExactly(UserRoleEnum.USER);
    }
}
