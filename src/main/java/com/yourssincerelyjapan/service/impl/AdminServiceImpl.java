package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.LastAdminException;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserRole;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import com.yourssincerelyjapan.service.AccountDeletionService;
import com.yourssincerelyjapan.service.AdminService;
import com.yourssincerelyjapan.security.UserSignOut;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminServiceImpl implements AdminService {

    private static final String ADMIN_CANNOT_BE_DELETED = "An admin can't be deleted. Take the admin role away first.";

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final AccountDeletionService accountDeletionService;
    private final UserSignOut userSignOut;
    private final ConfirmationRepository confirmationRepository;
    private final EmailRepository emailRepository;

    public AdminServiceImpl(UserRepository userRepository, UserRoleRepository userRoleRepository,
                            AccountDeletionService accountDeletionService, UserSignOut userSignOut,
                            ConfirmationRepository confirmationRepository, EmailRepository emailRepository) {

        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.accountDeletionService = accountDeletionService;
        this.userSignOut = userSignOut;
        this.confirmationRepository = confirmationRepository;
        this.emailRepository = emailRepository;
    }


    @Override
    @Transactional
    public boolean saveEditedUser(UserDTO userDTO, List<Long> selectedRoles) {

        // Validate everything before changing anything, so a rejected edit
        // never logs the user out or leaves the entity half-modified.
        if (selectedRoles == null || selectedRoles.isEmpty()) {
            return false;
        }

        final List<UserRole> roles = new ArrayList<>();

        for (Long selectedRole : new LinkedHashSet<>(selectedRoles)) {

            final Optional<UserRole> userRole = this.userRoleRepository.findById(selectedRole);

            if (userRole.isEmpty()) {
                return false;
            }

            roles.add(userRole.get());
        }

        final User user = this.userRepository.findById(userDTO.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User with id " + userDTO.getId() + " not found"));

        final String originalEmail = user.getEmail();

        final boolean emailChanged = !userDTO.getEmail().equalsIgnoreCase(originalEmail);

        if (emailChanged && this.userRepository.findByEmailIgnoreCase(userDTO.getEmail()).isPresent()) {
            return false;
        }

        final boolean staysAdmin = userDTO.isEnabled() && roleNames(roles).contains(UserRoleEnum.ADMIN);

        if (user.isEnabled() && roleNames(user.getRoles()).contains(UserRoleEnum.ADMIN) && !staysAdmin
                && !this.userRepository.existsAnotherWorking(UserRoleEnum.ADMIN, user.getId())) {
            throw new LastAdminException();
        }

        if (!user.getFullName().equals(userDTO.getFullName())) {

            user.setFullName(userDTO.getFullName());
        }

        if (emailChanged) {
            user.setEmail(userDTO.getEmail().toLowerCase());
        }

        // Roles are read only at login, so a role change must end the user's
        // current sessions for it to take effect.
        final boolean rolesChanged = !roleNames(user.getRoles()).equals(roleNames(roles));

        user.setRoles(roles);

        final boolean enabledChanged = user.isEnabled() != userDTO.isEnabled();

        if (enabledChanged) {
            user.setEnabled(userDTO.isEnabled());
            // "Email confirmed" set by hand: the sign-up link isn't needed, and the nightly clean-up must not take this
            // for an unconfirmed sign-up if it's set back later.
            if (user.isEnabled()) {
                this.confirmationRepository.deleteByUserId(user.getId());
            }
        }

        // The sign-up link went to the old address, so it must not confirm an account with the new one.
        // "Forgot password" confirms the new address.
        if (emailChanged && !user.isEnabled()) {
            this.confirmationRepository.deleteByUserId(user.getId());
        }

        // Copies of emails to the old address: deleting the account later couldn't find them any more.
        if (emailChanged) {
            this.emailRepository.moveWaitingMessages(originalEmail, user.getEmail());
            this.emailRepository.deleteAllFor(originalEmail);
        }

        // An admin's new email, or an email set back to not confirmed, must not be undone by an older link.
        if (emailChanged || (enabledChanged && !user.isEnabled())) {
            user.cancelPendingEmailChange();
            user.cancelPasswordReset();
        }

        if (emailChanged || rolesChanged || enabledChanged) {
            this.userSignOut.everywhere(originalEmail);
        }

        user.setModifiedOn(LocalDateTime.now());

        final User saved = this.userRepository.save(user);

        return this.userRepository.findById(saved.getId()).isPresent();
    }

    @Override
    @Transactional
    public boolean deleteUser(Long id) {

        // As with blocking: take the role away first, so no admin is gone by one wrong click, not even themselves.
        this.userRepository.findById(id)
                .filter(user -> roleNames(user.getRoles()).contains(UserRoleEnum.ADMIN))
                .ifPresent(admin -> {
                    throw new AccessDeniedException(ADMIN_CANNOT_BE_DELETED);
                });

        this.accountDeletionService.deleteAccount(id);

        return this.userRepository
                .findById(id)
                .isEmpty();
    }

    private static Set<UserRoleEnum> roleNames(List<UserRole> roles) {

        if (roles == null) {
            return Set.of();
        }

        return roles
                .stream()
                .map(UserRole::getName)
                .collect(Collectors.toSet());
    }

}
