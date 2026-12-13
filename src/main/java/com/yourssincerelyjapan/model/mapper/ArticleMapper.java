package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.utils.LocalDateTimeMapper;
import com.yourssincerelyjapan.utils.LocalDateTimeMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", uses = LocalDateTimeMapper.class)
public interface ArticleMapper {

    // The service fills in the rest of the new story.
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    @Mapping(target = "createdOn", qualifiedBy = LocalDateTimeMapping.class)
    @Mapping(target = "tags", ignore = true)
    Article newArticleDtoToArticle(ArticleDTO newArticleDTO);

    GetArticleDTO articleToGetArticleDto(Article article);
}
