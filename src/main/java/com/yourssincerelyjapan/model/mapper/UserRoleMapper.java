package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.UserRoleDTO;
import com.yourssincerelyjapan.model.entity.UserRole;
import org.mapstruct.Mapper;


@Mapper(componentModel = "spring")
public interface UserRoleMapper {

    UserRoleDTO userRoleToUserRoleDTO(UserRole userRole);
}
