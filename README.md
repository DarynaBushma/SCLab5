# Лабораторна робота №5: Мікросервісна декомпозиція (gRPC + JSON-RPC 2.0)

Монолітний застосунок розділено на два автономні мікросервіси на базі **Java 21** та **Spring Boot 4.1.1** із власними ізольованими базами даних PostgreSQL, міжсервісною взаємодією через **gRPC** (`proto/auth.proto` + `RBACServerInterceptor`) та зовнішнім інтерфейсом **JSON-RPC 2.0** (`POST /rpc`).

## Архітектура
1. **`user-service`** (`HTTP :8081`, `gRPC :9090`, БД `user-db`):
   * Реєстрація (`POST /register`), логін (`POST /login`), Argon2id, Access JWT.
   * gRPC-сервер `auth.AuthService/ValidateToken` із `RBACServerInterceptor` (перевіряє `authorization` у gRPC Metadata та повертає `PERMISSION_DENIED` при порушенні).
2. **`expense-service`** (`HTTP :8080`, БД `expense-db`):
   * Категорії, рахунки (Варіант 3) і витрати.
   * Синхронна валідація JWT через gRPC-виклик до `user-service:9090` із передачею токена у Metadata.
   * Публічний ендпоінт **`POST /rpc`** (JSON-RPC 2.0 із підтримкою одиночних і пакетних Batch-запитів: `create_record`, `get_records`, `create_account`, `topup_account`, `get_categories`).

## Інструкція щодо локального запуску через Docker Compose
1. Клонуйте репозиторій:
   ```bash
   git clone https://github.com/DarynaBushma/SCLab5.git
   cd SCLab5
   ```
2. Запустіть мікросервіси та ізольовані БД:
   ```bash
   docker compose up -d --build
   ```
3. Перевірка лінтера та тестів:
   ```bash
   ./mvnw checkstyle:check test
   ```

## Колекція Bruno OpenCollection
`bruno_collection/` містить YAML-запити для REST, JSON-RPC 2.0 (Single & Batch) та gRPC (`auth.AuthService/ValidateToken`, контракт у `proto/auth.proto`).
