create table weekly_assignments (
	id uuid primary key,
	store_id uuid not null,
	employee_id uuid not null,
	iso_year integer not null,
	week_number smallint not null check (week_number between 1 and 53),
	contracted_hours numeric(5, 2) not null check (contracted_hours >= 0 and contracted_hours <= 168),
	created_at timestamptz not null default now(),
	created_by varchar(100) not null,
	updated_at timestamptz not null default now(),
	updated_by varchar(100) not null,
	version bigint not null default 0,
	constraint fk_weekly_assignments_store foreign key (store_id) references stores (id) on delete no action,
	constraint fk_weekly_assignments_employee foreign key (employee_id) references employees (id) on delete no action,
	constraint uq_weekly_assignments_store_employee_week unique (store_id, employee_id, iso_year, week_number)
);

create index ix_weekly_assignments_employee on weekly_assignments (employee_id);
