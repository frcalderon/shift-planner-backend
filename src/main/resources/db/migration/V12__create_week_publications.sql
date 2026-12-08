-- one row per store week with the last publication; the snapshot keeps one row per employee with the published content
-- cascade: stores and employees without assignments (their FKs to weekly_assignments are no action) must stay deletable
create table week_publications (
	id uuid primary key,
	store_id uuid not null,
	iso_year integer not null,
	week_number smallint not null check (week_number between 1 and 53),
	published_at timestamptz not null,
	published_by varchar(100) not null,
	constraint fk_week_publications_store foreign key (store_id) references stores (id) on delete cascade,
	constraint uq_week_publications_store_week unique (store_id, iso_year, week_number)
);

-- shifts: canonical ordered form "<isoDay> HH:mm-HH:mm" joined by commas, empty when the employee has no shifts
create table week_publication_employees (
	publication_id uuid not null,
	employee_id uuid not null,
	contracted_hours numeric(5, 2) not null,
	shifts text not null,
	primary key (publication_id, employee_id),
	constraint fk_week_publication_employees_publication foreign key (publication_id)
		references week_publications (id) on delete cascade,
	constraint fk_week_publication_employees_employee foreign key (employee_id)
		references employees (id) on delete cascade
);

create index ix_week_publication_employees_employee on week_publication_employees (employee_id);
