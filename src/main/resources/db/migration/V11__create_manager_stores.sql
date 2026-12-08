create table manager_stores (
	manager_id varchar(255) not null,
	store_id uuid not null,
	created_at timestamptz not null default now(),
	created_by varchar(100) not null,
	constraint pk_manager_stores primary key (manager_id, store_id),
	constraint fk_manager_stores_store foreign key (store_id) references stores (id) on delete cascade
);

create index ix_manager_stores_store on manager_stores (store_id);
