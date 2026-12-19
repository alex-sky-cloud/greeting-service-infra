set search_path to lifecycle_jfr, public;

create table if not exists accounts (
    id bigint generated always as identity primary key,
    owner_name text not null,
    balance numeric(12, 2) not null,
    created_at timestamptz not null default now()
);

create index if not exists idx_accounts_owner_name on accounts (owner_name);
