# POS System: Backend

REST API for a retail Point of Sale system. Currency: LKR (Rs.).

> **Status:** Work in progress. The core flow works and is covered by automated tests, but it is not ready for production use yet (see [Roadmap](#roadmap)).

For an explanation of the system architecture, feature modules, domain model, workflows, and code-reading paths, see the [Project Overview](docs/PROJECT_OVERVIEW.md).

## Tech Stack

- Java 21, Spring Boot 4, Spring Security 7, Hibernate 7
- PostgreSQL with Flyway migrations
- Maven
- Tests: JUnit 5, AssertJ, Testcontainers (real PostgreSQL in Docker)

## Features

- [x] Session-based authentication with CSRF protection
- [x] One active session per user (a new login ends the old session)
- [x] Roles: `ADMIN` (owner) and `CASHIER`
- [x] User, category, product and customer management
- [x] Auto-generated SKU and barcode
- [x] Restock (single and bulk), stock adjustments, stock movement history
- [x] Store settings (store details, receipt footer, cash drawer on/off)
- [x] Cashier shifts with optional cash drawer counting and expected cash check
- [x] Sales: atomic checkout, per-item discounts, split payments (cash / card / other), change calculation, daily invoice numbers
- [x] Receipts: original and reprint, with print audit
- [x] Returns / exchanges (exchange only, 7-day window, defective items are not restocked)
- [x] Reports: sales summary, top products, low stock, daily sales, profit (admin only)
- [x] First-admin seeder from environment variables
- [x] Automated tests: unit tests and integration tests on a real PostgreSQL (checkout, returns, shift close)
- [x] Hide cost price from cashiers
- [x] Hide expected cash from cashiers at shift close (blind close)
- [ ] Sale void/cancel
- [ ] Production hardening (HTTPS, secure cookies, secrets)

## Architecture

Package-by-feature with layers: `Controller -> Service -> Repository`.
Entities never leave the service layer; DTOs are used for requests and responses.

```
src/main/java/com/pos/backend/
├── auth/  user/  category/  product/  customer/
├── shift/  stockmovement/  storesettings/
├── sale/  payment/  receipt/  returns/  report/
└── common/   (config, exception, util)

src/test/java/com/pos/backend/   (unit + integration tests)
```

Key rules:
- Money uses `BigDecimal`; prices and costs always come from the database, never from the request.
- Checkout, restock and returns run in a single database transaction (all or nothing).
- Stock is changed only by atomic SQL updates, so two cashiers can never oversell.
- Sale lines freeze the product name, SKU, price and cost at the time of sale.
- Net sales = sum of sale totals minus the value of returned items; the money received (cash + card + other) adds up to it.
- Cash drawer check at shift close counts only `CASH` payments (card/other and the value of returned items are not cash).

## Database migrations

Flyway manages the schema (`ddl-auto: validate`).

- `V1__init_schema.sql` is the complete baseline schema.
- New changes go in new files (`V2__...`, `V3__...`). **Applied migrations are never edited.**

## Getting Started

### Prerequisites

- JDK 21
- PostgreSQL 15+
- Docker (only to run the tests)

### Setup

1. Create the database:
   ```sql
   CREATE DATABASE pos;
   ```
2. Create a `.env` file in the project root (it is git-ignored). Use `.env.example` as a template:
   ```
   DB_USERNAME=your_db_user
   DB_PASSWORD=your_db_password

   # Only for the very first start, to create the first ADMIN
   ADMIN_USERNAME=owner
   ADMIN_PASSWORD=choose_a_strong_password
   ADMIN_FULL_NAME=Store Owner
   ```
3. Run the application (Flyway creates the tables):
   ```bash
   ./mvnw spring-boot:run
   ```

The API runs at `http://localhost:8080`. Allowed CORS origins are set with `app.cors.allowed-origins` in `application.yml`.

On an empty system, the first `ADMIN` is created from `ADMIN_USERNAME` / `ADMIN_PASSWORD`.
**Remove `ADMIN_PASSWORD` from `.env` after the first start** and change the password after the first login.
The seeder does nothing once an active `ADMIN` exists.

### Run the tests

Docker must be running (tests start a throw-away PostgreSQL container; your real database is never touched).

```bash
./mvnw test
```

## Authentication

1. `GET /api/auth/csrf` (sets the `XSRF-TOKEN` cookie)
2. `POST /api/auth/login` with `username`, `password` and the `X-XSRF-TOKEN` header
3. Send the `X-XSRF-TOKEN` header on every `POST`, `PUT`, `PATCH` and `DELETE`

The session cookie (`JSESSIONID`) is sent automatically. Idle timeout: 1 hour.
Logging in on another device ends the previous session of the same user.

## API Overview

| Path | Purpose | Access |
|---|---|---|
| `/api/auth` | Login, logout, current user | all |
| `/api/users` | User management | admin |
| `/api/categories` | Categories | read: all, write: admin |
| `/api/products` | Products, restock (single and `POST /restock` bulk), stock adjustment | read: all, write: admin |
| `/api/stock-movements` | Stock history | admin |
| `/api/customers` | Customers | all (changes: admin) |
| `/api/store-settings` | Store details and cash drawer setting | read: all, write: admin |
| `/api/shifts` | Open / close / list shifts | cashier (own), admin (all) |
| `/api/sales` | Checkout and sales history | cashier (own), admin (all) |
| `/api/sales/{id}/receipt` | Print / reprint a receipt | cashier (own), admin (all) |
| `/api/returns/lookup` | Find a sale by invoice number for a return | all |
| `/api/returns/exchange` | Exchange items | all |
| `/api/reports/*` | Sales summary, top products, low stock, daily sales, profit | admin |

## Roadmap

1. Role-based responses: hide cost price and expected cash from cashiers
2. Production hardening: HTTPS, `secure` cookies, secrets, CSRF token scheme review
3. Sale void/cancel