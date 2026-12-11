# virtual-threads-study

Курс к собеседованию по виртуальным потокам Java: JDK 27, теория с цитатами из первоисточников и рисунками, вопросы-ситуации для интервью и практика с тестами.

Начать с плана: [docs/virtual-threads-course/00-plan.md](docs/virtual-threads-course/00-plan.md).

## Темы

1. [Платформенный и виртуальный поток](docs/virtual-threads-course/01-model.md)
2. [Когда виртуальные потоки дают выигрыш](docs/virtual-threads-course/02-when-and-how.md)
3. [Блокировки и закрепление](docs/virtual-threads-course/03-locks-pinning.md)
4. [ScopedValue: контекст запроса](docs/virtual-threads-course/04-scoped-values.md)
5. [Структурная конкурентность](docs/virtual-threads-course/05-structured-concurrency.md)

## Запуск тестов

Пока задачи не решены, проект компилируется, а 17 тестов падают с сообщением `Задача NN.M не решена`.

```bash

cd /mnt/d/Project_infra/greeting-service-infra/virtual-threads-study
./gradlew test
```
