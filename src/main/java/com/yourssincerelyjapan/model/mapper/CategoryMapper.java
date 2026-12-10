package com.yourssincerelyjapan.model.mapper;

import com.yourssincerelyjapan.model.dto.index.GetCategoryDTO;
import com.yourssincerelyjapan.model.dto.index.GetCategoryNameDTO;
import com.yourssincerelyjapan.model.entity.Category;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CategoryMapper {

    // Articles are loaded separately with a "newest N" query; mapping this collection would load all of them.
    @Mapping(target = "articles", ignore = true)
    GetCategoryDTO categoryToGetCategoryDto(Category category);

    GetCategoryNameDTO categoryToGetCategoryNameDto(Category category);
}
