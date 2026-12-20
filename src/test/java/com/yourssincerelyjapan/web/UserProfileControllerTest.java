package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.TestImages;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

/** A member's own profile page, through the real web layer, security and database. */
@SpringBootTest
@AutoConfigureMockMvc
class UserProfileControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;

    @MockitoBean private EmailService emailService;

    private User member;

    @BeforeEach
    void setUp() {
        this.member = this.userRepository.save(User.builder()
                .email("profile-" + UUID.randomUUID() + "@test.bg")
                .fullName("Hana")
                .password("x")
                .enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .build());
    }

    private RequestPostProcessor asMember() {
        return user(this.member.getEmail()).roles("USER");
    }

    private User reload() {
        return this.userRepository.findById(this.member.getId()).orElseThrow();
    }

    @Test
    void visitorsAreSentToSignIn() throws Exception {
        this.mockMvc.perform(get("/users/profile")).andExpect(redirectedUrl("/users/login"));
    }

    @Test
    void aMemberSeesTheirOwnProfile() throws Exception {
        this.mockMvc.perform(get("/users/profile").with(asMember()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hana")))
                .andExpect(content().string(containsString(this.member.getEmail())));
    }

    @Test
    void aNewNameIsSaved() throws Exception {
        this.mockMvc.perform(patch("/users/profile/fullName").param("fullName", "Hana Sato").with(asMember()).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(request().sessionAttributeDoesNotExist("badNameData"));

        assertThat(reload().getFullName()).isEqualTo("Hana Sato");
    }

    @Test
    void aBlankTooLongOrLinkNameIsRefusedAndTheOldOneKept() throws Exception {
        for (String bad : new String[]{"   ", "x".repeat(31), "win bit.ly/x"}) {
            this.mockMvc.perform(patch("/users/profile/fullName").param("fullName", bad).with(asMember()).with(csrf()))
                    .andExpect(redirectedUrl("/users/profile"))
                    .andExpect(request().sessionAttribute("badNameData", true));
        }

        assertThat(reload().getFullName()).isEqualTo("Hana");
    }

    @Test
    void aProfilePictureCanBeAddedAndRemoved() throws Exception {
        this.mockMvc.perform(multipart("/users/profile/profilePicture")
                        .file(new MockMultipartFile("profilePicture", "me.jpg", "image/jpeg", TestImages.jpeg(300, 300)))
                        .with(request -> {
                            request.setMethod("PATCH");
                            return request;
                        })
                        .with(asMember()).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"));
        assertThat(reload().getProfilePicture()).isNotNull();

        this.mockMvc.perform(delete("/users/profile/deleteProfilePicture").with(asMember()).with(csrf()))
                .andExpect(redirectedUrl("/users/profile"))
                .andExpect(request().sessionAttributeDoesNotExist("badProfilePictureDelete"));
        assertThat(reload().getProfilePicture()).isNull();
    }
}
