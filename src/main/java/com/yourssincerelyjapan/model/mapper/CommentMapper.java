package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.CommentDTO;
import com.yourssincerelyjapan.model.dto.index.GetCommentDTO;
import com.yourssincerelyjapan.model.entity.Comment;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring")
public interface CommentMapper {

    // The service fills in the rest of the new comment.
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    // The date is always set by the server when it saves, never taken from the form.
    @Mapping(target = "createdOn", ignore = true)
    Comment commentDtoToComment(CommentDTO commentDTO);

    // The service adds the replies.
    @Mapping(target = "replies", ignore = true)
    GetCommentDTO commentToGetCommentDto(Comment comment);
}
