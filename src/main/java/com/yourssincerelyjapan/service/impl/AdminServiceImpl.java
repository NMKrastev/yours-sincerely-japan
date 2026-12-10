package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserAccountConfirmation;
import com.yourssincerelyjapan.model.entity.UserRole;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import com.yourssincerelyjapan.service.AdminService;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminServiceImpl implements AdminService {

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final ProfilePictureRepository profilePictureRepository;
    private final ArticlePictureRepository articlePictureRepository;
    private final ArticleRepository articleRepository;
    private final ConfirmationRepository confirmationRepository;
    private final CommentRepository commentRepository;
    private final SessionRegistry sessionRegistry;

    public AdminServiceImpl(UserRepository userRepository, UserRoleRepository userRoleRepository,
                            ProfilePictureRepository profilePictureRepository, ArticlePictureRepository articlePictureRepository,
                            ArticleRepository articleRepository, ConfirmationRepository confirmationRepository,
                            CommentRepository commentRepository, SessionRegistry sessionRegistry) {

        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.profilePictureRepository = profilePictureRepository;
        this.articlePictureRepository = articlePictureRepository;
        this.articleRepository = articleRepository;
        this.confirmationRepository = confirmationRepository;
        this.commentRepository = commentRepository;
        this.sessionRegistry = sessionRegistry;
    }


    @Override
    public boolean saveEditedUser(UserDTO userDTO, List<Long> selectedRoles) {

        // Validate everything before changing anything, so a rejected edit
        // never logs the user out or leaves the entity half-modified.
        if (selectedRoles == null || selectedRoles.isEmpty()) {
            return false;
        }

        final List<UserRole> roles = new ArrayList<>();

        for (Long selectedRole : selectedRoles) {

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
        }

        if (emailChanged || rolesChanged || enabledChanged) {
            this.invalidateUserSession(originalEmail);
        }

        user.setModifiedOn(LocalDateTime.now());

        final User saved = this.userRepository.save(user);

        return this.userRepository.findById(saved.getId()).isPresent();
    }

    @Override
    @Transactional
    public boolean deleteUser(Long id) {

        final User user = this.userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User with id " + id + " not found"));

        final Optional<UserAccountConfirmation> confirmation = this.confirmationRepository.findByUser(user);

        confirmation.ifPresent(this.confirmationRepository::delete);

        if (user.getProfilePicture() != null) {
            this.profilePictureRepository.delete(user.getProfilePicture());
        }

        user.getArticles()
                .forEach(a -> a.getPictures().forEach(p -> this.articlePictureRepository.deleteById(p.getId())));

        user.getArticles()
                        .forEach(a -> this.commentRepository.deleteAll(a.getComments()));

        user.getArticles()
                .forEach(a -> this.articleRepository.deleteById(a.getId()));

        this.commentRepository.deleteAll(user.getComments());

        this.invalidateUserSession(user.getEmail());

        this.userRepository.deleteById(user.getId());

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

    private void invalidateUserSession(String username) {

        final List<Object> principals = this.sessionRegistry.getAllPrincipals();

        for (Object principal : principals) {

            if (principal instanceof UserDetails userDetails) {

                if (userDetails.getUsername().equalsIgnoreCase(username)) {

                    //Invalidate each session associated with the user
                    final List<SessionInformation> sessions =
                            this.sessionRegistry.getAllSessions(userDetails, false);

                    for (SessionInformation sessionInformation : sessions) {
                        sessionInformation.expireNow();
                    }
                }
            }
        }
    }
}
