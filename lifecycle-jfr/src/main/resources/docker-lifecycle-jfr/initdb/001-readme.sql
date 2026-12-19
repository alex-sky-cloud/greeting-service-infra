-- Init при первом старте контейнера (пустой volume).
-- База lifecycle_jfr уже создаётся через POSTGRES_DB в docker-compose.
-- Схему и таблицы накатывает Flyway при старте LifecycleJfrApplication.

SELECT 1;
