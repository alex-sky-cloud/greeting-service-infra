-- Несколько платежей для каждого из трёх счетов из V2.
set search_path to lifecycle_jfr, public;

insert into payments (account_id, amount, purpose, status, created_at)
values (1, 120.00, 'Mobile top-up', 'COMPLETED', timestamptz '2026-12-01 10:15:00+03'),
       (1, 2500.00, 'Rent December', 'COMPLETED', timestamptz '2026-12-05 09:00:00+03'),
       (1, 89.90, 'Coffee subscription', 'DECLINED', timestamptz '2026-12-10 08:30:00+03'),
       (2, 45.00, 'Taxi', 'COMPLETED', timestamptz '2026-12-03 22:40:00+03'),
       (2, 300.00, 'Gym membership', 'PENDING', timestamptz '2026-12-12 18:05:00+03'),
       (3, 15.50, 'Bus ticket', 'COMPLETED', timestamptz '2026-12-07 07:55:00+03');
