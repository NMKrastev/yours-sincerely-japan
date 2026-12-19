package com.yourssincerelyjapan.init;

import com.yourssincerelyjapan.config.AdminConfiguration;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserRole;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** What each start of the app does with ADMIN_EMAIL, on the real database. Every test is rolled back. */
@SpringBootTest
@Transactional
class AdminEmailTest {

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private AdminConfiguration adminConfiguration;

    @Test
    void whoeverSignsUpWithTheAdminsOldEmailStaysAnOrdinaryMember() {
        final User admin = admin();
        admin.setEmail("moved-admin@test.bg");
        this.userRepository.saveAndFlush(admin);
        final User newcomer = this.userRepository.saveAndFlush(User.builder()
                .email(this.adminConfiguration.getEmail()).fullName("Newcomer").password("x").enabled(true)
                .createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());

        this.userService.administratorInit();

        assertThat(newcomer.getRoles()).extracting(UserRole::getName).containsExactly(UserRoleEnum.USER);
        assertThat(admin.getRoles()).extracting(UserRole::getName).contains(UserRoleEnum.ADMIN);
    }

    @Test
    void withNoAdminAtAllTheConfiguredAccountBecomesOneAgain() {
        this.userRepository.findAll().forEach(user -> {
            user.setRoles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)));
            this.userRepository.save(user);
        });
        this.userRepository.flush();

        this.userService.administratorInit();

        assertThat(admin().getRoles()).extracting(UserRole::getName).contains(UserRoleEnum.ADMIN);
    }

    private User admin() {
        return this.userRepository.findByEmailIgnoreCase(this.adminConfiguration.getEmail()).orElseThrow();
    }
}
