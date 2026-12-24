package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.UserDTO;

import java.util.List;

public interface AdminService {

    /** Throws LastAdminException if nobody could manage the site any more. False if another account has the email. */
    boolean saveEditedUser(UserDTO userDTO, List<Long> selectedRoles);

    boolean deleteUser(Long id);
}
