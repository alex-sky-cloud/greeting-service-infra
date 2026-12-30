# Шаг 9. postProcessAfterInitialization

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 9. Затем выполните практическое задание в этом файле.

На шаге 9 каждый **bean** снова проходит весь список **BeanPostProcessor**, уже после `@PostConstruct`, `afterPropertiesSet()` и custom init-method. В контейнер попадает то, что вернул последний обработчик.

Решение «нужен **proxy** или нет» принимает не аннотация `@Service`. Его принимают обработчики семейства **auto-proxy** и **advising**. **Advisor** состоит из **pointcut** (какие классы и методы подходят) и **advice** (что сделать вокруг вызова). Если хотя бы один **advisor** подходит, обработчик возвращает **proxy**. Если нет — исходный объект.

В проекте **proxy** создают разные обработчики.

`AnnotationAwareAspectJAutoProxyCreator` оборачивает `AccountServiceImpl` с `@Transactional`. **Advisor** — `BeanFactoryTransactionAttributeSourceAdvisor`, **advice** — `TransactionInterceptor`.

`PersistenceExceptionTranslationPostProcessor` оборачивает `JdbcAccountRepository` с `@Repository`. **Advisor** — `PersistenceExceptionTranslationAdvisor`. Этот обработчик наследует `AbstractAdvisingBeanPostProcessor`, не `AbstractAutoProxyCreator`.

`jdbcTemplate` **proxy** не получает: ни один **advisor** не подошёл.

Отдельного **BeanDefinition** у **proxy** нет. На шаге 2 сканирование создало один **BeanDefinition** класса `AccountServiceImpl`. По нему Spring на шагах 4–8 создал обычный объект в куче. На шаге 9 в карту **bean** кладётся **proxy**. Исходный объект не удаляют: внутри **proxy** на него указывает **target**. Из карты **bean** исходный объект не достать, к нему можно обратиться только через **proxy**.

Вызов метода с `@Transactional` идёт так: **proxy** → открытие транзакции → метод у исходного объекта.

Оба создателя **proxy** реализуют `Ordered`, а `LifecycleTraceProcessor` нет. Поэтому собственный обработчик в `postProcessAfterInitialization` уже видит **proxy**.

## Задание

Обычный запуск: [как запускать](README.md).

1. Найдите `[lifecycle] postProcessAfterInitialization  bean=accountServiceImpl` с `aopProxy=`.
2. Найдите ту же строку для `jdbcAccountRepository` и для `jdbcTemplate`.
3. В блоке `[proxy]` выпишите класс объекта, класс **target** и **advisor** у сервиса и у репозитория.
4. Найдите `[practice] BeanDefinition accountServiceImpl` и `[practice] singleton accountServiceImpl`.
5. Найдите `[tx] methodEnter` после блока `[demo]` и посмотрите стек в JFR у события `TX`.

## Что должно быть видно

  - **BeanDefinition** сервиса по-прежнему `AccountServiceImpl`. Singleton в контейнере — `AccountServiceImpl$$SpringCGLIB$$0`.
  - Строка `[proxy] accountServiceImpl`: class — **proxy**, **target** — `AccountServiceImpl`, **advisor** — `BeanFactoryTransactionAttributeSourceAdvisor`.
  - Репозиторий счетов: **proxy** `JdbcAccountRepository$$SpringCGLIB$$0`, **advisor** — `PersistenceExceptionTranslationAdvisor`.
  - `jdbcTemplate` **proxy** не получил.
  - На HTTP-запросе `txActive=true`, в стеке есть `TransactionInterceptor`.

Дополнительно по конспекту.

1. Найдите `[practice] singleton plainReportFormatter` — `advised=false`.
2. Найдите `[practice] singleton orderService` — `advised=true`.
3. Найдите `[practice] singleton customerDao` и `[practice] singleton notificationService` — оба `advised=true`.

Что должно быть видно.

  - `PlainReportFormatter` без аннотаций перехвата остаётся исходным объектом.
  - `OrderService` получает **proxy** из‑за `@Transactional`.
  - `CustomerDao` — из‑за `@Repository`.
  - `NotificationService` — из‑за `@Async`.
