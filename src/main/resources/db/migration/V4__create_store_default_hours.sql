create table store_default_hours (
	store_id uuid not null references stores (id) on delete cascade,
	day_of_week smallint not null check (day_of_week between 1 and 7),
	closed boolean not null,
	opens_at time,
	closes_at time,
	primary key (store_id, day_of_week),
	check ((closed and opens_at is null and closes_at is null)
		or (not closed and opens_at is not null and closes_at is not null and opens_at < closes_at)),
	check (opens_at is null
		or (extract(minute from opens_at)::int % 15 = 0 and extract(second from opens_at) = 0)),
	check (closes_at is null
		or (extract(minute from closes_at)::int % 15 = 0 and extract(second from closes_at) = 0))
);
