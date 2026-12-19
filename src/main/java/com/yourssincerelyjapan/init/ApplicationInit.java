package com.yourssincerelyjapan.init;

import com.yourssincerelyjapan.service.UserRoleService;
import com.yourssincerelyjapan.service.UserService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Makes sure that the roles and the admin account exist, at every start. */
@Component
public class ApplicationInit implements CommandLineRunner {

    private final UserService userService;
    private final UserRoleService userRoleService;

    public ApplicationInit(UserService userService, UserRoleService userRoleService) {
        this.userService = userService;
        this.userRoleService = userRoleService;
    }

    @Override
    public void run(String... args) {

        // Roles first: the admin account and new registrations depend on them.
        this.userRoleService.initRoles();
        this.userService.administratorInit();
    }
}
