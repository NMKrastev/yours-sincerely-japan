package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.UserRoleDTO;

import java.util.List;
import java.util.Map;

public interface UserRoleService {

    /**
     * Creates every role from UserRoleEnum that is missing from the database.
     */
    void initRoles();

    List<UserRoleDTO> getAllRoles();

    Map<Long, UserRoleDTO> getAllRolesMap();

    Map<Long, String> rolesListToRolesMap(List<UserRoleDTO> roles);
}
