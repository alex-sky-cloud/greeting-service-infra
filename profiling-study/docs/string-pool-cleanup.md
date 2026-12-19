## Оглавление

1. [Очистка String pool (StringTable) в HotSpot JDK 17](#очистка-string-pool-stringtable-в-hotspot-jdk-17)
2. [Слабая ссылка WeakHandle](#слабая-ссылка-weakhandle)
3. [Кто вызывает очистку](#кто-вызывает-очистку)
4. [Рост таблицы (grow)](#рост-таблицы-grow)
5. [Вывод](#вывод)

<a id="очистка-string-pool-stringtable-в-hotspot-jdk-17"></a>

# Очистка String pool (StringTable) в HotSpot JDK 17

Документ описывает, как HotSpot JDK 17 убирает из **StringTable** строки, на которые не осталось сильных ссылок.

**StringTable** хранит записи пула как слабые ссылки. Сборщик мусора очищает такую ссылку. Служебный поток потом удаляет мёртвую запись из таблицы или увеличивает таблицу.

<a id="слабая-ссылка-weakhandle"></a>

## Слабая ссылка WeakHandle

Запись **StringTable** — это **WeakHandle**.

**WeakHandle** — указатель на объект, который лежит в хранилище `OopStorage`. Сборщик мусора обрабатывает это хранилище как слабое.

Если значение стало `NULL`, его очистил сборщик мусора. **StringTable** считает такую запись мёртвой.

Источник: `src/hotspot/share/oops/weakHandle.hpp` в JDK 17.

```text
A WeakHandle is a pointer to an oop that is stored in an OopStorage that is
processed weakly by GC. The runtime structures that reference the oop must test
if the value is NULL. If it is NULL, it has been cleaned out by GC.
```

**StringTable** создаёт это хранилище под именем `StringTable Weak`. Значение в таблице имеет тип **WeakHandle**. Если `peek()` вернул `NULL`, запись помечена мёртвой.

```text
typedef WeakHandle Value;

_oop_storage = OopStorageSet::create_weak("StringTable Weak", mtSymbol);

oop val_oop = value.peek();
if (val_oop == NULL) {
  *is_dead = true;
}
```

<a id="кто-вызывает-очистку"></a>

## Кто вызывает очистку

Сборщик мусора сам `clean_dead_entries` не вызывает.

Сборщик мусора вызывает `gc_notification`, когда посчитал мёртвые слабые ссылки.

`gc_notification` будит служебный поток, если выполняется хотя бы одно условие.

1. Мёртвых записей больше, чем живых.
2. Таблица длиннее предпочтительного размера.
3. Мёртвых записей больше половины.

Если работа уже запланирована, `gc_notification` сразу выходит.

`trigger_concurrent_work` ставит флаг `_has_work` и будит `Service_lock`.

Поток `ServiceThread` в методе `service_thread_entry` видит `StringTable::has_work()` и вызывает `do_concurrent_work`.

`do_concurrent_work` выбирает одно из двух действий.

1. Если таблица перегружена и ещё не максимальная, метод вызывает `grow`.
2. Иначе метод вызывает `clean_dead_entries`.

В `stringTable.inline.hpp` вызова `clean_dead_entries` нет.

```text
void StringTable::gc_notification(size_t num_dead) {
  if (has_work()) {
    return;
  }
  if ((dead_factor > load_factor) ||
      (load_factor > PREF_AVG_LIST_LEN) ||
      (dead_factor > CLEAN_DEAD_HIGH_WATER_MARK)) {
    trigger_concurrent_work();
  }
}

void StringTable::do_concurrent_work(JavaThread* jt) {
  // We prefer growing, since that also removes dead items
  if (load_factor > PREF_AVG_LIST_LEN && !_local_table->is_max_size_reached()) {
    grow(jt);
  } else {
    clean_dead_entries(jt);
  }
}
```

<a id="рост-таблицы-grow"></a>

## Рост таблицы (grow)

Рост таблицы — это удвоение **StringTable**, когда цепочки стали слишком длинными.

Вызов идёт из `do_concurrent_work`, если таблица перегружена и ещё не максимальная.

Сама функция `grow` в `stringTable.cpp` только запускает `GrowTask`. Узлы перебирает хеш-таблица.

```text
void StringTable::grow(JavaThread* jt) {
  StringTableHash::GrowTask gt(_local_table);
  if (!gt.prepare(jt)) {
    return;
  }
  gt.done(jt);
  _current_size = table_size();
}
```

Новая таблица создаётся на один двоичный разряд больше. Размер становится вдвое больше.

```text
_new_table = new InternalTable(_table->_log2_size + 1);
```

Живые записи раскладываются по старому номеру и по номеру плюс старый размер. Деление идёт по следующему биту того же hash. Новый hash при росте не считают. Пересчёт hash делает отдельная функция `rehash_table`.

Мёртвые слабые ссылки в новую таблицу не переносят. Их узлы удаляют.

```text
size_t aux_hash = CONFIG::get_hash(*aux->value(), &dead_hash);
if (dead_hash) {
  delete_me = aux;
  // This item is dead, move both list to next
}
if (delete_me != NULL) {
  Node::destroy_node(_context, delete_me);
}
```

<a id="вывод"></a>

## Вывод

Без сильных ссылок объекты `String` со временем удаляет сборщик мусора. Мёртвые записи после этого убираются из **StringTable**. Поэтому пул не раздувает кучу до `OutOfMemoryError`.
