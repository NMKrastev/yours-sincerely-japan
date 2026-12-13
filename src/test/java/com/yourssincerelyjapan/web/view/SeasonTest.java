package com.yourssincerelyjapan.web.view;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.MonthDay;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonTest {

    @ParameterizedTest
    @CsvSource({
            "1, 1, WINTER", "2, 29, WINTER", "3, 14, WINTER",
            "3, 15, SPRING", "5, 31, SPRING",
            "6, 1, SUMMER", "9, 30, SUMMER",
            "10, 1, AUTUMN", "11, 30, AUTUMN",
            "12, 1, WINTER", "12, 31, WINTER"})
    void seasonsChangeOnTheirFirstDay(int month, int day, Season season) {
        assertThat(Season.on(MonthDay.of(month, day))).isEqualTo(season);
    }

    @ParameterizedTest
    @EnumSource
    void everySeasonHasItsPhoto(Season season) {
        assertThat(getClass().getResource("/static" + season.getPhoto())).isNotNull();
    }
}
