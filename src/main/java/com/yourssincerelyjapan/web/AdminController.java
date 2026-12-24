package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.exception.LastAdminException;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.dto.UserRoleDTO;
import com.yourssincerelyjapan.service.AdminService;
import com.yourssincerelyjapan.service.UserRoleService;
import com.yourssincerelyjapan.service.UserService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Set;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.CHOOSE_ROLE;

@Controller
@RequestMapping("/admin/users")
public class AdminController {

    static final String EMAIL_TAKEN = "Another account uses this email.";

    private final AdminService adminService;
    private final UserService userService;
    private final UserRoleService userRoleService;

    public AdminController(AdminService adminService, UserService userService,
                           UserRoleService userRoleService) {

        this.adminService = adminService;
        this.userService = userService;
        this.userRoleService = userRoleService;
    }

    @ModelAttribute("allRoles")
    public void initUserRoles(Model model) {

        final List<UserRoleDTO> allRoles = this.userRoleService.getAllRoles();

        model.addAttribute("allRoles", allRoles);
    }

    @GetMapping("/all")
    public ModelAndView getAllUsers(ModelAndView modelAndView) {

        final List<UserDTO> allUsers = this.userService.getAllUsers();

        modelAndView.addObject("allUsers", allUsers);

        modelAndView.setViewName("all-users");

        return modelAndView;
    }

    @GetMapping("/edit/{id}")
    public ModelAndView editUser(@PathVariable("id") Long id) {

        final UserDTO userDTO = this.userService.findUser(id);

        return new ModelAndView("edit-user", "userDTO", userDTO)
                .addObject("userRoles", this.userRoleService.rolesListToRolesMap(userDTO.getRoles()));
    }

    @PatchMapping("/edit/{id}")
    public ModelAndView editUser(@PathVariable("id") Long id,
                                 @Valid UserDTO userDTO,
                                 BindingResult bindingResult,
                                 @RequestParam(name = "selectedRoles", defaultValue = "") List<Long> selectedRoles) {

        // The address says which user it is, whatever the form says.
        userDTO.setId(id);

        final List<UserRoleDTO> chosenRoles = this.userRoleService.getAllRoles().stream()
                .filter(role -> selectedRoles.contains(role.getId())).toList();

        if (chosenRoles.isEmpty() || chosenRoles.size() != Set.copyOf(selectedRoles).size()) {
            bindingResult.rejectValue("roles", "empty", CHOOSE_ROLE);
        }

        if (!bindingResult.hasErrors()) {

            try {
                if (this.adminService.saveEditedUser(userDTO, selectedRoles)) {
                    return new ModelAndView("redirect:/admin/users/all");
                }
                bindingResult.rejectValue("email", "taken", EMAIL_TAKEN);
            } catch (LastAdminException e) {
                bindingResult.rejectValue("roles", "lastAdmin", e.getMessage());
            }
        }

        // The form again, with what they wrote and the roles they chose still in it.
        return new ModelAndView("edit-user", "userRoles", this.userRoleService.rolesListToRolesMap(chosenRoles));
    }

    @DeleteMapping("/delete/{id}")
    public ModelAndView deleteUser(ModelAndView modelAndView,
                                   @PathVariable("id") Long id) {

        final boolean isDeleted = this.adminService.deleteUser(id);

        if (isDeleted) {

            modelAndView.setViewName("redirect:/admin/users/all");

        } else {

            modelAndView.addObject("userNotDeleted", true);

            modelAndView.setViewName("redirect:/admin/users/all");

        }

        return modelAndView;
    }
}
