create table employees (
	id uuid primary key,
	name varchar(100) not null check (btrim(name) <> ''),
	email varchar(254) not null,
	default_contracted_hours numeric(5, 2) not null check (default_contracted_hours >= 0 and default_contracted_hours <= 168),
	created_at timestamptz not null default now(),
	created_by varchar(100) not null,
	updated_at timestamptz not null default now(),
	updated_by varchar(100) not null,
	version bigint not null default 0
);

create unique index uq_employees_email_lower on employees (lower(email));
