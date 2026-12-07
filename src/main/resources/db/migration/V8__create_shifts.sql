create table shifts (
	id uuid primary key,
	assignment_id uuid not null,
	day_of_week smallint not null check (day_of_week between 1 and 7),
	start_time time not null,
	end_time time not null,
	created_at timestamptz not null default now(),
	created_by varchar(100) not null,
	updated_at timestamptz not null default now(),
	updated_by varchar(100) not null,
	version bigint not null default 0,
	constraint fk_shifts_assignment foreign key (assignment_id) references weekly_assignments (id) on delete cascade,
	check (start_time < end_time),
	check (extract(minute from start_time)::int % 15 = 0 and extract(second from start_time) = 0),
	check (extract(minute from end_time)::int % 15 = 0 and extract(second from end_time) = 0)
);

create index ix_shifts_assignment on shifts (assignment_id);
