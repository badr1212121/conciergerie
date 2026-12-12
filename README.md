# Conciergerie

Short-term rental management system for Marrakech — bookings, turnovers,
expenses and monthly owner statements under a *mandat de gestion*.

Design and rationale: [SYSTEM-DESIGN.md](SYSTEM-DESIGN.md)

## Stack

- Java 21, Spring Boot 3.4, Maven
- PostgreSQL 16 (exclusion constraints make overlapping bookings impossible)
- Flyway migrations
- React + TypeScript (from phase 5)
- Testcontainers, ArchUnit, jqwik

## Running locally

```bash
docker compose up -d          # PostgreSQL on 5432, Mailpit UI on 8025
cd backend && mvn spring-boot:run
```

- API: http://localhost:8080
- Swagger: http://localhost:8080/swagger-ui
- Health: http://localhost:8080/actuator/health

## Tests

```bash
cd backend && mvn verify
```

Integration tests start their own PostgreSQL container — Docker must be
running. H2 is not usable here: it has no `EXCLUDE` constraints, so the
migrations would not even apply.

## Build phases

| Phase | Scope | Status |
|---|---|---|
| 0 | Foundation: build, CI, Testcontainers, ArchUnit | done |
| 1 | First thread: property, booking, PDF statement | next |
| 2 | Expenses and the approval limit | |
| 3 | Cleaning tasks | |
| 4 | Security and scoping | |
| 5 | Operator UI | |
| 6 | Cleaner UI | |
| 7 | Owner portal | |
| 8 | Production deployment | |

## Conventions

- Money is `Money`/`numeric`, never `double`
- Dates are half-open: `[check_in, check_out)` — the checkout day is free
- Time comes from an injected `Clock`, never `LocalDate.now()`
- A module never touches another module's `internal` package
- Issued statements are immutable; corrections are new statements
