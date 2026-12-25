package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.entity.*;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import com.yourssincerelyjapan.security.UserSignOut;
import com.yourssincerelyjapan.service.AccountDeletionService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserRoleRepository userRoleRepository;

    @Mock
    private UserSignOut userSignOut;

    @Mock
    private AccountDeletionService accountDeletionService;

    @Mock
    private com.yourssincerelyjapan.repository.ConfirmationRepository confirmationRepository;

    @Mock
    private com.yourssincerelyjapan.repository.EmailRepository emailRepository;

    @InjectMocks
    private AdminServiceImpl adminService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void saveEditedUser_SuccessfulEdit() {

        UserDTO userDTO = createdUserDTO();

        List<Long> selectedRoles = new ArrayList<>();
        selectedRoles.add(1L);

        User existingUser = createdExistingUser();

        UserRole userRole = new UserRole(UserRoleEnum.USER);

        when(this.userRepository.findById(1L)).thenReturn(Optional.of(existingUser));
        when(this.userRoleRepository.findById(1L)).thenReturn(Optional.of(userRole));
        when(this.userRepository.save(existingUser)).thenAnswer(call -> {
            when(this.userRepository.findById(any())).thenReturn(Optional.of(existingUser));
            return existingUser;
        });

        assertTrue(this.adminService.saveEditedUser(userDTO, selectedRoles));

        assertEquals("New Full Name", existingUser.getFullName());
        assertEquals("new.email@example.com", existingUser.getEmail());
        assertTrue(existingUser.isEnabled());
        assertEquals(1, existingUser.getRoles().size());
        assertEquals(userRole.getName(), existingUser.getRoles().get(0).getName());
        assertNotNull(existingUser.getModifiedOn());
        // Their contact messages that still wait move first, then the copies for the old address go.
        final var inOrder = org.mockito.Mockito.inOrder(this.emailRepository);
        inOrder.verify(this.emailRepository).moveWaitingMessages("old.email@example.com", "new.email@example.com");
        inOrder.verify(this.emailRepository).deleteAllFor("old.email@example.com");
    }

    @Test
    void saveEditedUser_NoRolesSelected_RejectedWithoutChanges() {

        User existingUser = createdExistingUser();

        when(this.userRepository.findById(1L)).thenReturn(Optional.of(existingUser));

        assertFalse(this.adminService.saveEditedUser(createdUserDTO(), List.of()));
        assertFalse(this.adminService.saveEditedUser(createdUserDTO(), null));

        assertEquals("Old Full Name", existingUser.getFullName());
        assertEquals("old.email@example.com", existingUser.getEmail());
        verify(this.userRepository, never()).save(any());
        verify(this.userSignOut, never()).everywhere(anyString());
    }

    @Test
    void saveEditedUser_EmailTakenInOtherCase_Rejected() {

        User existingUser = createdExistingUser();
        UserDTO userDTO = createdUserDTO();
        userDTO.setEmail("Taken@Example.com");

        when(this.userRepository.findById(1L)).thenReturn(Optional.of(existingUser));
        when(this.userRoleRepository.findById(1L)).thenReturn(Optional.of(new UserRole(UserRoleEnum.USER)));
        when(this.userRepository.findByEmailIgnoreCase("Taken@Example.com")).thenReturn(Optional.of(new User()));

        assertFalse(this.adminService.saveEditedUser(userDTO, List.of(1L)));

        assertEquals("old.email@example.com", existingUser.getEmail());
        verify(this.userRepository, never()).save(any());
    }

    @Test
    void saveEditedUser_RolesChanged_ExpiresUserSessions() {

        User existingUser = createdExistingUser();
        existingUser.setEnabled(true);

        UserDTO userDTO = createdUserDTO();
        userDTO.setFullName("Old Full Name");
        userDTO.setEmail("old.email@example.com");


        when(this.userRepository.findById(1L)).thenReturn(Optional.of(existingUser));
        when(this.userRoleRepository.findById(1L)).thenReturn(Optional.of(new UserRole(UserRoleEnum.USER)));
        when(this.userRoleRepository.findById(2L)).thenReturn(Optional.of(new UserRole(UserRoleEnum.ADMIN)));
        when(this.userRepository.save(any())).thenReturn(existingUser);

        // One role sent twice is given once.
        this.adminService.saveEditedUser(userDTO, List.of(1L, 2L, 1L));

        assertEquals(2, existingUser.getRoles().size());
        verify(this.userSignOut).everywhere("old.email@example.com");
    }

    @Test
    void saveEditedUser_NothingChanged_KeepsUserSessions() {

        User existingUser = createdExistingUser();
        existingUser.setEnabled(true);

        UserDTO userDTO = createdUserDTO();
        userDTO.setFullName("Old Full Name");
        userDTO.setEmail("old.email@example.com");

        when(this.userRepository.findById(1L)).thenReturn(Optional.of(existingUser));
        when(this.userRoleRepository.findById(1L)).thenReturn(Optional.of(new UserRole(UserRoleEnum.USER)));
        when(this.userRepository.save(any())).thenReturn(existingUser);

        this.adminService.saveEditedUser(userDTO, List.of(1L));

        verify(this.userSignOut, never()).everywhere(anyString());
    }

    @Test
    void deleteUserUsesTheSharedAccountDeletion() {

        when(this.userRepository.findById(1L)).thenReturn(Optional.empty());

        assertTrue(this.adminService.deleteUser(1L));
        verify(this.accountDeletionService).deleteAccount(1L);
    }

    private UserDTO createdUserDTO() {

        UserDTO userDTO = new UserDTO();
        userDTO.setId(1L);
        userDTO.setFullName("New Full Name");
        userDTO.setEmail("new.email@example.com");
        userDTO.setEnabled(true);

        return userDTO;
    }

    private User createdExistingUser() {

        return User
                .builder()
                .fullName("Old Full Name")
                .email("old.email@example.com")
                .roles(List.of(new UserRole(UserRoleEnum.USER)))
                .enabled(false)
                .build();
    }

}
