package com.yourssincerelyjapan.web.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Month;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonTest {

    @Test
    void everyMonthHasItsSeason() {
        assertThat(Arrays.stream(Month.values()).map(Season::of)).containsExactly(
                Season.WINTER, Season.WINTER,
                Season.SPRING, Season.SPRING, Season.SPRING,
                Season.SUMMER, Season.SUMMER, Season.SUMMER,
                Season.AUTUMN, Season.AUTUMN, Season.AUTUMN,
                Season.WINTER);
    }

    @ParameterizedTest
    @EnumSource
    void everySeasonHasItsPhoto(Season season) {
        assertThat(getClass().getResource("/static" + season.getPhoto())).isNotNull();
    }
}
