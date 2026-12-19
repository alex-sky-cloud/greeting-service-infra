-- V0: схема для демонстрации жизненного цикла бина и JFR.
-- Flyway (create-schemas: true) создаёт пустую lifecycle_jfr до этой миграции.

CREATE SCHEMA IF NOT EXISTS lifecycle_jfr AUTHORIZATION CURRENT_USER;
