# Схема данных

Создаётся Hibernate отдельно в каждой H2; `ddl-auto=create-drop` выбран для учебного
in-memory окружения. Имена camelCase физических столбцов преобразуются Spring в snake_case.

| БД | Таблица | Поля и ограничения |
|---|---|---|
| Booking | users | id PK identity; username NOT NULL UNIQUE; password BCrypt NOT NULL; role USER/ADMIN; enabled |
| Booking | bookings | id UUID PK; user_id NOT NULL FK users; request_id UUID UNIQUE NOT NULL; room_id; requested_room_id; hotel_id; auto_select; start_date; end_date; status PENDING/CONFIRMED/CANCELLED; created_at; compensation_needed; failure_reason |
| Hotel | hotels | id PK identity; name NOT NULL; address NOT NULL |
| Hotel | rooms | id PK identity; hotel_id NOT NULL FK hotels; number NOT NULL; available; times_booked; UNIQUE(hotel_id, number) |
| Hotel | room_reservations | booking_id UUID PK; room_id; start_date; end_date; active |

Индексы: rooms(times_booked,id), room_reservations(room_id,active,start_date,end_date),
bookings(user_id,created_at), bookings(status,compensation_needed,created_at).
Идентификатор room_id в Booking - удалённая ссылка, FK между БД невозможен.
Reservation хранит room_id как локальный ключ без FK, чтобы сохранять tombstone
после удаления неактивного номера. У tombstone даты могут быть NULL.
Удаление номера с активными резервированиями запрещено; удаление отеля со связанными
номерами блокируется FK. Пользователи удаляются логически для сохранения истории.

Конкуренция: PESSIMISTIC_WRITE по Room при confirm/release и по User при старте
бронирования; уникальный request_id защищает также конкуренцию разных пользователей.
Смена статусов выполняется под PESSIMISTIC_WRITE по Booking. Транзакции не держат
блокировку во время сетевых вызовов. Пересечение: `existing.start < requested.end`
и `existing.end > requested.start`. Проверка и запись слота происходят в одной транзакции.

## Журнал идемпотентности CRUD

В каждой бизнес-БД также создаются request_mutex(id PK) и
request_results(scope_key PK, payload_hash, response_json). Ключ scope_key - SHA-256
от пользователя, метода контроллера и Idempotency-Key. Сохраняется хеш типизированных
аргументов и успешный JSON-ответ, но не исходное тело/пароль. Для регистрации ответ
содержит выданный JWT. Проверка прав выполняется и при повторной выдаче результата.

Короткие CRUD-транзакции сериализуются строкой request_mutex; изменение и запись
результата фиксируются атомарно. Сага и сетевые вызовы этим механизмом не оборачиваются.
При ошибке транзакция и запись журнала откатываются. Журнал живёт до остановки H2.
Booking дополнительно хранит failure_status: повтор неуспешного POST возвращает
сохранённые статус и сообщение; traceId и timestamp относятся к текущему запросу.

## Конкурентная запись резервирования

Подтверждение и компенсация создают новые записи через INSERT. Уникальный booking_id сохраняет первую запись при конфликте между номерами. Счётчик меняется только после успешной записи. Два регрессионных теста проверяют эти сценарии на H2.
