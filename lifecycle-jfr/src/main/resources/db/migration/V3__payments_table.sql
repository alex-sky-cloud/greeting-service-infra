-- Платежи по счёту. Таблицу читает Spring Data JPA через PaymentRepository.
set search_path to lifecycle_jfr, public;

create table if not exists payments (
    id bigint generated always as identity primary key,
    -- Внешний ключ на счёт: платёж всегда принадлежит существующему счёту.
    account_id bigint not null references accounts (id),
    amount numeric(12, 2) not null check (amount > 0),
    purpose varchar(120) not null,
    -- Значения enum PaymentStatus: COMPLETED, PENDING, DECLINED.
    status varchar(20) not null,
    created_at timestamp with time zone not null default now()
);

-- Запрос «платежи счёта, новые сверху» идёт по account_id и сортирует по created_at.
create index if not exists idx_payments_account_created on payments (account_id, created_at desc);
