# docker-lifecycle-jfr

Локальный PostgreSQL **только для проекта lifecycle-jfr**.

| Параметр | Значение |
|----------|----------|
| Контейнер | `lifecycle-jfr-postgres` |
| База | `lifecycle_jfr` (создаётся при первом `compose up`) |
| Порт на хосте | **5436** (чтобы не конфликтовать с `docker-greeting` :5432, `docker-reactive-study` :5434, `docker-reactor-workshop` :5435) |
| Пользователь | `app` / `app` |

## Быстрый старт

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr/src/main/resources/docker-lifecycle-jfr
cp .env.example .env
docker compose up -d
```

Проверка:

```bash

docker exec lifecycle-jfr-postgres psql -U app -d lifecycle_jfr -c "SELECT current_database();"
```
