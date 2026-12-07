package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class StoreScheduleId implements Serializable {

	@Column(name = "store_id", nullable = false)
	private UUID storeId;

	@Column(name = "iso_year", nullable = false)
	private int isoYear;

	@Column(name = "week_number", nullable = false)
	private short weekNumber;

	@Column(name = "day_of_week", nullable = false)
	private short dayOfWeek;

}
