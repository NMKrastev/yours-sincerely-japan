package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Article;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring")
public interface ArticleMapper {

    // The service fills in the rest of the new story.
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    // The date is always set by the server when it saves, never taken from the form.
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "tags", ignore = true)
    Article newArticleDtoToArticle(ArticleDTO newArticleDTO);

    GetArticleDTO articleToGetArticleDto(Article article);
}
