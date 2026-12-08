package com.frcalderon.shiftplanner.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.frcalderon.shiftplanner.shared.domain.exception.DomainValidationException;

class IsoWeekTest {

	@ParameterizedTest
	@ValueSource(ints = { 2020, 2026 })
	void week53ExistsInLongYears(int year) {
		assertThat(new IsoWeek(year, 53).week()).isEqualTo(53);
	}

	@ParameterizedTest
	@ValueSource(ints = { 2021, 2022, 2023, 2024, 2025, 2027 })
	void week53DoesNotExistInShortYears(int year) {
		assertThatThrownBy(() -> new IsoWeek(year, 53)).isInstanceOfSatisfying(DomainValidationException.class, ex -> {
			assertThat(ex.field()).isEqualTo("week");
			assertThat(ex.code()).isEqualTo("InvalidIsoWeek");
		});
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, -1, 54, 100 })
	void rejectsWeeksOutOfRange(int week) {
		assertThatThrownBy(() -> new IsoWeek(2026, week)).isInstanceOf(DomainValidationException.class);
	}

	@ParameterizedTest
	@ValueSource(ints = { 10000, 0, -2026 })
	void rejectsYearsOutOfRange(int year) {
		assertThatThrownBy(() -> new IsoWeek(year, 1)).isInstanceOfSatisfying(DomainValidationException.class,
				ex -> assertThat(ex.field()).isEqualTo("year"));
	}

	@ParameterizedTest
	@ValueSource(ints = { 1, 1999, 2101, 9999 })
	void acceptsAnyYearFromOneToNineNineNineNine(int year) {
		assertThat(new IsoWeek(year, 1).year()).isEqualTo(year);
	}

	@Test
	void ofDateUsesTheIsoWeekBasedYear() {
		assertThat(IsoWeek.of(LocalDate.of(2024, 12, 30))).isEqualTo(new IsoWeek(2025, 1));
		assertThat(IsoWeek.of(LocalDate.of(2021, 1, 3))).isEqualTo(new IsoWeek(2020, 53));
	}

	@Test
	void mondayIsTheFirstDayOfTheWeek() {
		assertThat(new IsoWeek(2025, 1).monday()).isEqualTo(LocalDate.of(2024, 12, 30));
		assertThat(new IsoWeek(2020, 53).monday()).isEqualTo(LocalDate.of(2020, 12, 28));
		assertThat(new IsoWeek(2026, 43).monday()).isEqualTo(LocalDate.of(2026, 10, 19));
	}

	@Test
	void aWeekHasEndedOnlyFromTheMondayAfterItsSunday() {
		var week = new IsoWeek(2026, 43);

		assertThat(week.hasEndedBy(LocalDate.of(2026, 10, 19))).isFalse();
		assertThat(week.hasEndedBy(LocalDate.of(2026, 10, 25))).isFalse();
		assertThat(week.hasEndedBy(LocalDate.of(2026, 10, 26))).isTrue();
	}

	@Test
	void week53EndsOnTheSundayBeforeIsoWeekOneOfTheNextYear() {
		var week = new IsoWeek(2020, 53);

		assertThat(week.hasEndedBy(LocalDate.of(2021, 1, 3))).isFalse();
		assertThat(week.hasEndedBy(LocalDate.of(2021, 1, 4))).isTrue();
	}

}
