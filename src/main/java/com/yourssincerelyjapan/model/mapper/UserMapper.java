package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.model.dto.index.GetUserDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.utils.*;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", uses = {PasswordEncoderMapper.class, StringToLowerCaseMapper.class})
public interface UserMapper {

    // The service fills in the rest of the new user.
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    @Mapping(target = "profilePicture", ignore = true)
    @Mapping(target = "password", qualifiedBy = PasswordEncoderMapping.class)
    @Mapping(target = "email", qualifiedBy = StringToLowerCaseMapping.class)
    User userRegistrationDtoToUserEntity(UserRegistrationDTO userDTO);

    UserDTO userToUserDto(User user);

    GetUserDTO userToGetUserDto(User user);

    //User userDtoToUserEntity(UserDTO userDTO);
}
