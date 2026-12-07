package com.frcalderon.shiftplanner.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class PageResultTest {

	@Test
	void totalPagesRoundsUp() {
		assertThat(new PageResult<>(List.of(1, 2), 0, 2, 5).totalPages()).isEqualTo(3);
		assertThat(new PageResult<>(List.of(1, 2), 0, 2, 4).totalPages()).isEqualTo(2);
	}

	@Test
	void totalPagesIsZeroWhenEmpty() {
		assertThat(new PageResult<Integer>(List.of(), 0, 20, 0).totalPages()).isZero();
	}

}
