# lifecycle-jfr

Отдельный Spring Boot-проект: жизненный цикл бина через JDK Flight Recorder.

Стек: Java 27, Spring Boot 4, MVC, Flyway, PostgreSQL, виртуальные потоки. Доступ к данным двумя способами: `JdbcTemplate` (счета) и Spring Data JPA (платежи).

Как запустить и что смотреть — [docs/bean-lifecycle-jfr.md](docs/bean-lifecycle-jfr.md).

Практические задания: один урок на каждый из одиннадцати шагов — [docs/lessons/README.md](docs/lessons/README.md).
