# Файл additional-spring-configuration-metadata.json

## Для чего нужен этот файл

IntelliJ IDEA подсказывает ключи в `application.yaml` и показывает их описание. Эти данные она берёт из файла `META-INF/spring-configuration-metadata.json`. Этот файл генерирует при компиляции `spring-boot-configuration-processor`. Процессор читает классы с аннотацией `@ConfigurationProperties` и записывает в файл их поля.

Для полей элементов списка процессор ключи не создаёт. В проекте это поля `name` и `delay` у записей в списках `stub.news-sources` и `stub.currency-mirrors`. Без описания IntelliJ подчёркивает такие ключи как неизвестные. Поэтому их описание задано вручную в файле `additional-spring-configuration-metadata.json`.

## Как это работает

1. Gradle копирует этот файл из `src/main/resources/META-INF` в `build/resources/main/META-INF`.
2. При компиляции процессор находит этот файл и объединяет его содержимое со сгенерированными ключами.
3. Результат попадает в `build/classes/java/main/META-INF/spring-configuration-metadata.json`.
4. IntelliJ читает итоговый файл и показывает подсказки для всех ключей.

## Что нужно, кроме этого файла

1. Зависимость процессора в `build.gradle`:

```groovy
dependencies {
    annotationProcessor 'org.springframework.boot:spring-boot-configuration-processor'
}
```

2. Зависимость компиляции от копирования ресурсов в `build.gradle`. Без неё процессор может запуститься раньше, чем Gradle скопирует файл, и ручные ключи не попадут в итоговый файл.

```groovy
tasks.named('compileJava') {
    inputs.files(tasks.named('processResources'))
}
```

3. Классы с аннотацией `@ConfigurationProperties`. В проекте это `AggregatorProperties` и `StubProperties` из пакета `ru.interview.loom.config`.

4. Сборка проекта. После изменения этого файла нажмите Reload All Gradle Projects в окне Gradle, а затем Build | Build Project. Подсказки обновятся после сборки.

5. IntelliJ IDEA Ultimate. Подсказки для файлов конфигурации Spring Boot показывает её встроенный плагин Spring. В Community Edition такой поддержки нет.

## Формат записи

Каждый ключ описывается отдельным объектом в массиве `properties`:

```json
{
  "name": "stub.news-sources[].delay",
  "type": "java.time.Duration",
  "description": "обычная задержка ответа источника новостей",
  "sourceType": "ru.interview.loom.config.StubProperties$Endpoint"
}
```

- `name` задаёт полное имя ключа. Квадратные скобки `[]` означают элемент списка.
- `type` задаёт тип значения. По нему IntelliJ проверяет, что значение записано правильно.
- `description` задаёт текст подсказки.
- `sourceType` указывает класс, в котором объявлено поле.

## Документация

Spring Boot, раздел Configuration Metadata: https://docs.spring.io/spring-boot/specification/configuration-metadata/annotation-processor.html
