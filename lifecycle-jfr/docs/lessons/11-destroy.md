# Шаг 11. Destroy

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 11. Затем выполните практическое задание в этом файле.

При закрытии **ApplicationContext** контейнер для каждого singleton вызывает **callback** уничтожения в таком порядке:

1. Метод с `@PreDestroy` — его выполняет `CommonAnnotationBeanPostProcessor`.
2. `DisposableBean.destroy()`.
3. Custom destroy-method из `@Bean(destroyMethod = "...")`.

**Connection pool** HikariCP закрывается методом `close()`: Spring находит этот метод как destroy-method у **bean** `dataSource`.

Оба шага у прикладного сервиса идут на **platform**-потоке остановки JVM.

## Задание

Обычный запуск: [как запускать](README.md).

1. Оставьте приложение запущенным после блока JFR.
2. Нажмите `Ctrl+C`.
3. Найдите `[lifecycle] preDestroy  bean=accountServiceImpl`.
4. Сразу после него найдите `[lifecycle] destroy  bean=accountServiceImpl`.

## Что должно быть видно

  - Сначала `preDestroy`, затем `destroy`.
  - Оба шага идут на **platform**-потоке остановки JVM.

Дополнительно по конспекту.

1. Найдите `[lifecycle] preDestroy  bean=auditBuffer`, затем `[lifecycle] destroy  bean=auditBuffer`.
2. Найдите `[lifecycle] stopRefresh  bean=currencyRateProvider`.

Что должно быть видно.

  - У `AuditBuffer` сначала `@PreDestroy`, затем `DisposableBean.destroy()`.
  - `stopRefresh` — `destroyMethod` из `@Bean`, после init-методов этого объекта.
