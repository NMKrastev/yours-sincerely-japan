package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.CommentDTO;
import com.yourssincerelyjapan.model.dto.index.GetCommentDTO;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.utils.LocalDateTimeMapper;
import com.yourssincerelyjapan.utils.LocalDateTimeMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", uses = LocalDateTimeMapper.class)
public interface CommentMapper {

    // The service fills in the rest of the new comment.
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    @Mapping(target = "createdOn", qualifiedBy = LocalDateTimeMapping.class)
    Comment commentDtoToComment(CommentDTO commentDTO);

    // The service adds the replies.
    @Mapping(target = "replies", ignore = true)
    GetCommentDTO commentToGetCommentDto(Comment comment);
}
