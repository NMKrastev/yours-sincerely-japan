package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.AdminConfiguration;
import com.yourssincerelyjapan.media.PreparedPicture;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.model.dto.UserRoleDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.model.entity.UserRole;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.model.mapper.UserMapper;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.ProfilePictureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserRoleRepository userRoleRepository;

    @Mock
    private ProfilePictureService pictureService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AdminConfiguration adminConfiguration;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserMapper userMapper;

    @Mock
    private com.yourssincerelyjapan.security.AttemptLimits attemptLimits;

    @Mock
    private com.yourssincerelyjapan.service.EmailService emailService;

    @Mock
    private UserServiceImpl userService;

    @BeforeEach
    void setup() {
        MockitoAnnotations.openMocks(this);
        when(pictureService.prepareAndSave(any(), any())).thenAnswer(call ->
                call.<Function<PreparedPicture, ?>>getArgument(1).apply(new PreparedPicture(call.getArgument(0), List.of())));

        userService =
                new UserServiceImpl(userRepository,
                        userRoleRepository,
                        pictureService,
                        userMapper,
                        adminConfiguration,
                        passwordEncoder,
                        eventPublisher,
                        attemptLimits,
                        emailService,
                        new TransactionTemplate(mock(PlatformTransactionManager.class)));
    }

    @Test
    void administratorInit() {

        when(userRoleRepository.findByName(UserRoleEnum.USER)).thenReturn(new ArrayList<>());
        when(userRepository.count()).thenReturn(0L);
        when(adminConfiguration.getFullName()).thenReturn("Admin");
        when(adminConfiguration.getEmail()).thenReturn("admin@example.com");
        when(adminConfiguration.getPassword()).thenReturn("admin_password");
        when(passwordEncoder.encode("admin_password")).thenReturn("encoded_password");
        when(userRepository.save(any(User.class))).thenReturn(new User());

        userService.administratorInit();

        verify(userRepository, times(1)).save(any(User.class));
    }

    @Test
    void administratorInit_SomeoneElseIsAdmin_TheConfiguredEmailGetsNothing() {

        User member = createTestUser();
        member.setRoles(new ArrayList<>(List.of(new UserRole(UserRoleEnum.USER))));

        when(adminConfiguration.getEmail()).thenReturn("admin@example.com");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(member));
        when(userRepository.existsByRolesName(UserRoleEnum.ADMIN)).thenReturn(true);
        when(userRoleRepository.findAll())
                .thenReturn(List.of(new UserRole(UserRoleEnum.ADMIN), new UserRole(UserRoleEnum.USER)));

        userService.administratorInit();

        assertEquals(1, member.getRoles().size());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void administratorInit_UnconfirmedAccount_GetsNothing() {

        User member = createTestUser();
        member.setEnabled(false);
        member.setRoles(new ArrayList<>());

        when(adminConfiguration.getEmail()).thenReturn("admin@example.com");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(member));
        when(userRoleRepository.findAll()).thenReturn(List.of(new UserRole(UserRoleEnum.ADMIN)));

        userService.administratorInit();

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void administratorInit_ExistingAdminWithoutRoles_GetsAllRoles() {

        User admin = createTestUser();
        admin.setRoles(new ArrayList<>());

        List<UserRole> allRoles = List.of(new UserRole(UserRoleEnum.ADMIN), new UserRole(UserRoleEnum.USER));

        when(adminConfiguration.getEmail()).thenReturn("admin@example.com");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRoleRepository.findAll()).thenReturn(allRoles);

        userService.administratorInit();

        assertEquals(2, admin.getRoles().size());
        verify(userRepository, times(1)).save(admin);
    }

    @Test
    void administratorInit_ExistingAdminWithAllRoles_NotSaved() {

        User admin = createTestUser();
        admin.setRoles(new ArrayList<>(List.of(new UserRole(UserRoleEnum.ADMIN), new UserRole(UserRoleEnum.USER))));

        when(adminConfiguration.getEmail()).thenReturn("admin@example.com");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRoleRepository.findAll())
                .thenReturn(List.of(new UserRole(UserRoleEnum.ADMIN), new UserRole(UserRoleEnum.USER)));

        userService.administratorInit();

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerUser_EmailTakenInOtherCase_LooksTheSameButSavesNothing() throws IOException {

        UserRegistrationDTO userDTO = createUserRegistrationDTO();

        when(userRepository.findByEmailIgnoreCase(userDTO.getEmail())).thenReturn(Optional.of(new User()));

        when(attemptLimits.tryAccountExistsNotice(any())).thenReturn(true);

        assertTrue(userService.registerUser(userDTO));
        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder).encode(userDTO.getPassword());
        verify(emailService).sendAccountExistsNotice(any(), any());
    }

    @Test
    void registerUser() throws IOException {

        UserRegistrationDTO userDTO = createUserRegistrationDTO();

        UserProfilePicture profilePicture = getProfilePicture();

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("password")).thenReturn("encoded_password");
        when(pictureService.saveProfilePicture(any())).thenReturn(profilePicture);
        when(userMapper.userRegistrationDtoToUserEntity(userDTO)).thenReturn(new User());
        when(userRepository.save(any(User.class))).thenReturn(new User());

        boolean result = userService.registerUser(userDTO);

        assertTrue(result);
        verify(userRepository, times(1)).save(any(User.class));
    }

    @Test
    void saveEnabledUser() {

        when(userRepository.save(any(User.class))).thenReturn(new User());

        userService.saveEnabledUser(new User());

        verify(userRepository, times(1)).save(any(User.class));
    }

    @Test
    void getAllUsers() {

        when(userRepository.findAll()).thenReturn(List.of(new User()));

        List<UserDTO> result = userService.getAllUsers();

        assertNotNull(result);
        assertEquals(1, result.size());
    }

    @Test
    void findUser() {

        when(userRepository.findById(1L)).thenReturn(Optional.of(new User()));
        when(userMapper.userToUserDto(any(User.class))).thenReturn(new UserDTO());

        UserDTO result = userService.findUser(1L);

        assertNotNull(result);
    }

    @Test
    void findUserByEmail() {

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(new User()));

        Optional<User> result = userService.findUserByEmail("test@example.com");

        assertNotNull(result);
        assertTrue(result.isPresent());
    }

    @Test
    void getUserDtoByEmail() {

        UserDetails principal = createUserDetails();
        User user = createTestUser();
        UserDTO userDTO = createUserDTO();

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(userMapper.userToUserDto(user)).thenReturn(userDTO);

        UserDTO result = userService.getUserDtoByEmail(principal);

        assertNotNull(result);
    }

    @Test
    void updateFullName() {

        UserDetails principal = createUserDetails();

        final User user = new User();
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userRepository.findById(any())).thenReturn(Optional.of(user));

        assertTrue(userService.updateFullName(principal, "  New Full Name "));

        assertEquals("New Full Name", user.getFullName());
    }

    @Test
    void updateProfilePicture() throws IOException {

        UserDetails principal = createUserDetails();
        MultipartFile profilePicture = getMockMultipartFile();

        final User user = new User();
        final UserProfilePicture before = getProfilePicture();
        final UserProfilePicture picture = getProfilePicture();
        user.setProfilePicture(before);
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(pictureService.saveProfilePicture(any())).thenReturn(picture);
        when(userRepository.save(user)).thenReturn(user);
        when(userRepository.findById(any())).thenReturn(Optional.of(user));

        assertTrue(userService.updateProfilePicture(principal, profilePicture));

        assertSame(picture, user.getProfilePicture());
        verify(pictureService).deleteProfilePicture(before);
    }

    @Test
    void deleteProfilePicture() {

        final User user = new User();
        final UserProfilePicture picture = getProfilePicture();
        user.setProfilePicture(picture);

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userRepository.findById(any())).thenReturn(Optional.of(user));

        assertTrue(userService.deleteProfilePicture(createUserDetails()));

        assertNull(user.getProfilePicture());
        verify(pictureService).deleteProfilePicture(picture);
    }

    @Test
    void deleteProfilePictureWithoutOne() {

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(new User()));

        assertTrue(userService.deleteProfilePicture(createUserDetails()));

        verify(pictureService, never()).deleteProfilePicture(any());
    }

    private static UserProfilePicture getProfilePicture() {
        return UserProfilePicture.builder()
                .name("test.jpg")
                .type("image/jpeg")
                .build();
    }

    private UserRegistrationDTO createUserRegistrationDTO() throws IOException {
        return UserRegistrationDTO
                .builder()
                .fullName("Test")
                .email("test@example.com")
                .password("password")
                .confirmPassword("password")
                .profilePicture(getMockMultipartFile())
                .build();
    }

    private static MockMultipartFile getMockMultipartFile() throws IOException {

        byte[] content = {1, 2, 3, 4, 5};

        return new MockMultipartFile(
                "file",
                "filename.txt",
                "text/plain",
                content
        );
    }

    private User createTestUser() {

        return User.builder()
                .email("test@example.com")
                .fullName("Test User")
                .roles(Collections.singletonList(new UserRole(UserRoleEnum.USER)))
                .enabled(true)
                .build();
    }

    private UserDetails createUserDetails() {

        return new org.springframework.security.core.userdetails.User(
                "test@example.com",
                "password",
                getAuthorities());
    }

    private Collection<? extends GrantedAuthority> getAuthorities() {

        GrantedAuthority authority = new SimpleGrantedAuthority("ROLE_USER");

        return Collections.singletonList(authority);
    }

    private UserDTO createUserDTO() {

        return new UserDTO(
                1L,
                "test",
                "test@example.com",
                List.of(new UserRoleDTO(1L, "USER")),
                true,
                null,
                null, null, null, false, null, true);

    }

}