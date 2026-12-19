# Flash Sale Engine

High-concurrency flash-sale checkout service built with **Java 21**, **Spring Boot 3**, and **Spring Data JPA / Hibernate**, designed for zero-oversell inventory reservation and idempotent order retries.

## Architecture & Key Design Decisions

- **Explicit Transaction Boundaries (`TransactionTemplate`):** Wraps `checkoutOnce` inside `CheckoutService` with `PROPAGATION_REQUIRED` to avoid `@Transactional` self-invocation pitfalls during retries.
- **Pluggable Locking Modes:**
  - `PESSIMISTIC`: Uses `findByIdForUpdate` (`PESSIMISTIC_WRITE`) to serialize contention on a single product row.
  - `OPTIMISTIC`: Uses JPA `@Version` checks with bounded retry (`maxAttempts = 8`) and conflict fallback.
- **Idempotency & Replay Protection:** Persists `Idempotency-Key` mappings in `idempotency` (`saveAndFlush`) so duplicate requests and post-conflict retries resolve deterministically instead of double-charging.
- **REST API (`OrderController`):** Exposes `POST /api/orders` accepting `Idempotency-Key`, `locking` (`PESSIMISTIC` | `OPTIMISTIC`), and `OrderRequest`.

## Stress Test Results (`FlashSaleStressTest`)

500 concurrent threads contending for 10 units of stock (32-thread pool, with duplicate idempotency keys every 50th request):

| Mode | Created | Remaining Stock | Orders | Replays | Elapsed |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `PESSIMISTIC` | 10 | 0 | 10 | 9 | 282.56 ms |
| `OPTIMISTIC` | 10 | 0 | 10 | 0 | 105.73 ms |

Under `OPTIMISTIC`, contention on shared idempotency keys surfaces `DataIntegrityViolationException` during retry loops; `IDEMPOTENT_REPLAY` responses return `success=true` while the stress harness strictly counts `CREATED` outcomes.

## Running Tests

In IntelliJ IDEA:
1. Reload Maven (`pom.xml` -> **Maven -> Reload Project**).
2. Run `FlashSaleStressTest`.