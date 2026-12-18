package com.yourssincerelyjapan;

import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.repository.CategoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/** The test database's data.sql must load; an error in it is skipped silently (continue-on-error). */
@SpringBootTest
class TestDataTest {

    @Autowired private CategoryRepository categoryRepository;

    @Test
    void everyCategoryIsInTheTestDatabase() {
        for (CategoryEnum name : CategoryEnum.values()) {
            assertThat(this.categoryRepository.findByName(name)).as(name.name()).isNotNull();
        }
    }
}
