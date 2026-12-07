alter table employees add column current_balance numeric(9, 2) not null default 0;

-- no action (not restrict): the violation message then names the constraint, which the adapters translate to 409
create table balance_movements (
	id uuid primary key,
	employee_id uuid not null,
	hours_amount numeric(7, 2) not null check (hours_amount <> 0 and abs(hours_amount) <= 9999.99),
	type varchar(30) not null check (type in ('MANUAL_ADJUSTMENT', 'WEEK_CLOSURE')),
	reason varchar(500) not null check (btrim(reason) <> ''),
	year int,
	week_number int check (week_number between 1 and 53),
	store_id uuid,
	created_at timestamptz not null default now(),
	created_by varchar(100) not null,
	constraint fk_balance_movements_employee foreign key (employee_id) references employees (id) on delete no action,
	constraint fk_balance_movements_store foreign key (store_id) references stores (id) on delete no action,
	constraint ck_balance_movements_type_week check (
		(type = 'WEEK_CLOSURE' and year is not null and week_number is not null and store_id is not null)
		or (type = 'MANUAL_ADJUSTMENT' and year is null and week_number is null and store_id is null))
);

create index ix_balance_movements_employee_created on balance_movements (employee_id, created_at desc, id desc);
create index ix_balance_movements_store on balance_movements (store_id) where store_id is not null;
