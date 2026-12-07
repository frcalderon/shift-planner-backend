-- cascade: a store without assignments or movements (their FKs are no action) must be deletable even if it closed empty weeks
create table week_closures (
	id uuid primary key,
	store_id uuid not null,
	iso_year integer not null,
	week_number smallint not null check (week_number between 1 and 53),
	closed_at timestamptz not null,
	closed_by varchar(100) not null,
	constraint fk_week_closures_store foreign key (store_id) references stores (id) on delete cascade,
	constraint uq_week_closures_store_week unique (store_id, iso_year, week_number)
);

-- defence in depth: even if the closure check were skipped, an employee cannot be consolidated twice for a store and week
create unique index uq_balance_movements_week_closure
	on balance_movements (employee_id, store_id, year, week_number) where type = 'WEEK_CLOSURE';
