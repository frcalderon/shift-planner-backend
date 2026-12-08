package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "week_publications")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class WeekPublicationJpaEntity {

	@Id
	@GeneratedValue
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "store_id", nullable = false, updatable = false)
	private UUID storeId;

	@Column(name = "iso_year", nullable = false, updatable = false)
	private int isoYear;

	@Column(name = "week_number", nullable = false, updatable = false)
	private short weekNumber;

	@Column(name = "published_at", nullable = false)
	private Instant publishedAt;

	@Column(name = "published_by", nullable = false, length = 100)
	private String publishedBy;

	@ElementCollection
	@CollectionTable(name = "week_publication_employees", joinColumns = @JoinColumn(name = "publication_id"))
	private List<PublishedEmployeeEmbeddable> employees = new ArrayList<>();

}
