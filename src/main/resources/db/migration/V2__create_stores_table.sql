create table stores (
	id uuid primary key,
	name varchar(100) not null check (btrim(name) <> ''),
	address varchar(255),
	created_at timestamptz not null default now(),
	created_by varchar(100) not null,
	updated_at timestamptz not null default now(),
	updated_by varchar(100) not null,
	version bigint not null default 0
);
