package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.config.AdminConfiguration;
import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserRole;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.model.mapper.UserMapper;
import com.yourssincerelyjapan.event.OnRegistrationCompleteEvent;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ProfilePictureService;
import com.yourssincerelyjapan.service.UserService;
import com.yourssincerelyjapan.utils.NameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;


@Service
public class UserServiceImpl implements UserService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final ProfilePictureService pictureService;
    private final ApplicationEventPublisher eventPublisher;
    private final UserMapper userMapper;
    private final AdminConfiguration adminConfiguration;
    private final PasswordEncoder passwordEncoder;
    private final AttemptLimits attemptLimits;
    private final EmailService emailService;
    private final TransactionTemplate transaction;

    public UserServiceImpl(UserRepository userRepository, UserRoleRepository userRoleRepository,
                           ProfilePictureService pictureService, UserMapper userMapper,
                           AdminConfiguration adminConfiguration, PasswordEncoder passwordEncoder,
                           ApplicationEventPublisher eventPublisher, AttemptLimits attemptLimits,
                           EmailService emailService, TransactionTemplate transaction) {

        this.userRepository = userRepository;
        this.pictureService = pictureService;
        this.userRoleRepository = userRoleRepository;
        this.userMapper = userMapper;
        this.adminConfiguration = adminConfiguration;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.attemptLimits = attemptLimits;
        this.emailService = emailService;
        this.transaction = transaction;
    }

    @Override
    public void administratorInit() {

        final List<UserRole> roles = this.userRoleRepository.findAll();

        final Optional<User> existingAdmin =
                this.userRepository.findByEmailIgnoreCase(this.adminConfiguration.getEmail());

        if (existingAdmin.isPresent()) {
            // An admin created before the roles existed (e.g. data.sql not run yet) would otherwise get 403 everywhere.
            // But once the site has an admin, ADMIN_EMAIL alone makes nobody else one: if the admin moves to another
            // address, whoever signs up with the old one later is an ordinary member.
            if (existingAdmin.get().isEnabled() && this.isAdminOrNobodyIs(existingAdmin.get())) {
                this.grantMissingRoles(existingAdmin.get(), roles);
            } else {
                LOGGER.warn("The account with ADMIN_EMAIL was not made an admin: it isn't confirmed, or the site has another admin");
            }
            return;
        }

        if (this.userRepository.count() == 0) {

            final User admin = User
                    .builder()
                    .fullName(this.adminConfiguration.getFullName())
                    .email(this.adminConfiguration.getEmail())
                    .password(this.passwordEncoder.encode(this.adminConfiguration.getPassword()))
                    .enabled(true)
                    .createdOn(LocalDateTime.now())
                    .roles(roles)
                    .build();

            this.userRepository.save(admin);
        }
    }

    private boolean isAdminOrNobodyIs(User user) {

        final boolean isAdmin = user.getRoles() != null
                && user.getRoles().stream().anyMatch(role -> role.getName() == UserRoleEnum.ADMIN);

        return isAdmin || !this.userRepository.existsByRolesName(UserRoleEnum.ADMIN);
    }

    private void grantMissingRoles(User user, List<UserRole> roles) {

        final List<UserRole> userRoles = user.getRoles() == null
                ? new ArrayList<>()
                : new ArrayList<>(user.getRoles());

        final Set<UserRoleEnum> current = userRoles
                .stream()
                .map(UserRole::getName)
                .collect(Collectors.toSet());

        final List<UserRole> missing = roles
                .stream()
                .filter(role -> !current.contains(role.getName()))
                .toList();

        if (missing.isEmpty()) {
            return;
        }

        userRoles.addAll(missing);
        user.setRoles(userRoles);
        user.setModifiedOn(LocalDateTime.now());

        this.userRepository.save(user);
    }

    @Override
    public boolean registerUser(UserRegistrationDTO userDTO) {

        if (!userDTO.getPassword().equals(userDTO.getConfirmPassword())) {
            return false;
        }

        final PreparedPicture picture = userDTO.getProfilePicture().isEmpty() ? null
                : this.pictureService.prepare(userDTO.getProfilePicture());

        this.transaction.executeWithoutResult(status -> this.registerUser(userDTO, picture));

        return true;
    }

    private void registerUser(UserRegistrationDTO userDTO, PreparedPicture picture) {

        final Optional<User> member = this.userRepository.findByEmailIgnoreCase(userDTO.getEmail());
        if (member.isPresent()) {
            this.answerLikeANewAccount(userDTO, picture, member.get());
            return;
        }

        final User newUser = this.userMapper.userRegistrationDtoToUserEntity(userDTO);
        newUser.setProfilePicture(picture == null ? null : this.pictureService.saveProfilePicture(picture));
        newUser.setRoles(this.userRoleRepository.findByName(UserRoleEnum.USER));
        newUser.setCreatedOn(LocalDateTime.now());

        final User savedUser = this.userRepository.save(newUser);

        this.eventPublisher.publishEvent(new OnRegistrationCompleteEvent(savedUser));
    }

    /**
     * The sign-up page must not tell who has an account, so this looks the same to the visitor as a new one: the same
     * checks of the photo, the same work, the same answer. Only the member hears of it, by email.
     */
    private void answerLikeANewAccount(UserRegistrationDTO userDTO, PreparedPicture picture, User member) {

        if (picture != null) {
            this.pictureService.deleteProfilePicture(this.pictureService.saveProfilePicture(picture));
        }
        // Takes as long as for a new account.
        this.passwordEncoder.encode(userDTO.getPassword());

        if (this.attemptLimits.tryAccountExistsNotice(member.getEmail())) {
            this.emailService.sendAccountExistsNotice(member.getFullName(), member.getEmail());
        }
    }

    @Override
    public void saveEnabledUser(User user) {
        this.userRepository.save(user);
    }

    @Override
    public List<UserDTO> getAllUsers() {

        return this.userRepository
                .findAll()
                .stream()
                .map(this.userMapper::userToUserDto)
                .toList();
    }

    @Override
    public UserDTO findUser(Long id) {

        return this.userRepository
                .findById(id)
                .map(this.userMapper::userToUserDto)
                .orElseThrow(() -> new ResourceNotFoundException("User with id " + id + " not found"));
    }

    @Override
    public Optional<User> findUserByEmail(String username) {

        return this.userRepository
                .findByEmail(username);
    }

    @Override
    public UserDTO getUserDtoByEmail(UserDetails principal) {

        final User user = this.userRepository
                .findByEmail(principal.getUsername())
                .get();

        return this.userMapper.userToUserDto(user);
    }

    @Override
    public boolean updateFullName(UserDetails principal, String fullName) {

        fullName = fullName == null ? null : fullName.strip();
        if (fullName == null || fullName.isBlank() || fullName.length() > 30 || NameRules.hasLink(fullName)) {
            return false;
        }

        final User user = this.userRepository
                .findByEmail(principal.getUsername())
                .get();

        user.setFullName(fullName);

        final User saved = this.userRepository.save(user);

        return this.userRepository
                .findById(saved.getId())
                .isPresent();
    }

    @Override
    public boolean updateProfilePicture(UserDetails principal, MultipartFile profilePicture) {

        if (profilePicture == null || profilePicture.isEmpty()) {
            return false;
        }

        final PreparedPicture picture = this.pictureService.prepare(profilePicture);

        return Boolean.TRUE.equals(this.transaction.execute(status -> this.updateProfilePicture(principal, picture)));
    }

    private boolean updateProfilePicture(UserDetails principal, PreparedPicture picture) {

        final User user = this.userRepository
                .findByEmail(principal.getUsername())
                .get();

        final UserProfilePicture oldProfilePicture = user.getProfilePicture();

        final UserProfilePicture userProfilePicture =
                this.pictureService.saveProfilePicture(picture);

        user.setProfilePicture(userProfilePicture);

        final User saved = this.userRepository.save(user);

        if (oldProfilePicture != null) {
            this.pictureService.deleteProfilePicture(oldProfilePicture);
        }

        return this.userRepository
                .findById(saved.getId())
                .isPresent();
    }

    @Override
    @Transactional
    public boolean deleteProfilePicture(UserDetails principal) {

        final User user = this.userRepository
                .findByEmail(principal.getUsername())
                .get();

        final UserProfilePicture profilePicture = user.getProfilePicture();

        if (profilePicture == null) {
            // Already deleted, for example in another tab.
            return true;
        }

        user.setProfilePicture(null);

        final User saved = this.userRepository.save(user);

        this.pictureService.deleteProfilePicture(profilePicture);

        return this.userRepository
                .findById(saved.getId())
                .isPresent();
    }

}
