# POS System: Backend

REST API for a retail Point of Sale system. Currency: LKR (Rs.).

> **Status:** Feature-complete MVP, covered by automated tests. See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) before running it in production.

## Tech Stack

- Java 21, Spring Boot 4, Spring Security 7, Hibernate 7
- PostgreSQL with Flyway migrations
- Maven
- Tests: JUnit 5, AssertJ, Testcontainers (a real PostgreSQL in Docker)

## Features

- Session-based authentication with CSRF protection; one active session per user (a new login ends the old one)
- Roles: `ADMIN` (owner) and `CASHIER`
- User, category, product and customer management; auto-generated SKU and barcode
- Stock: restock (single and bulk), adjustments, full stock movement history
- Store settings: store details, receipt footer, cash drawer on/off
- Cashier shifts with optional cash drawer counting; at close, the expected cash is checked (cash payments only)
- Sales: atomic checkout, per-item discounts, split payments (cash / card / other), change calculation, daily invoice numbers
- Receipts: original and reprint, with a print audit
- Returns / exchanges (exchange only, 7-day window; defective items are not restocked)
- Sale void (admin only, only while the sale's shift is open)
- Reports (admin only): sales summary, top products, low stock, daily sales, profit
- Role-based responses: cashiers never see the cost price or the expected cash at shift close
- First-admin seeder from environment variables
- Production profile: secure cookies, HTTPS-ready, no error details in responses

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
docs/DEPLOYMENT.md               (server setup, HTTPS, backups)
```

Key rules:
- Money uses `BigDecimal`; prices and costs always come from the database, never from the request.
- Checkout, restock, returns and voids run in a single database transaction (all or nothing).
- Stock is changed only by atomic SQL updates, so two cashiers can never oversell. Voiding the same sale twice at once is blocked by a row lock.
- Sale lines freeze the product name, SKU, price and cost at the time of sale.
- Net sales = sum of sale totals minus the value of returned items; the money received (cash + card + other) adds up to it.
- The cash drawer check at shift close counts only `CASH` payments (card/other, voided sales and the value of returned items are not cash).
- Stock history is never erased: every change (sale, return, void, restock, adjustment) is a row.

## Database migrations

Flyway manages the schema (`ddl-auto: validate`).

- `V1__init_schema.sql` is the complete baseline schema.
- New changes go in new files (`V2__...`, `V3__...`). **Applied migrations are never edited.**
- Flyway never baselines an unknown database (`baseline-on-migrate: false`).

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
   Optional in development: `DB_URL` (default `jdbc:postgresql://localhost:5432/pos`) and `CORS_ALLOWED_ORIGINS` (default `http://localhost:5173`).
3. Run the application (Flyway creates the tables):
   ```bash
   ./mvnw spring-boot:run
   ```

The API runs at `http://localhost:8080`.

On an empty system, the first `ADMIN` is created from `ADMIN_USERNAME` / `ADMIN_PASSWORD`.
**Remove `ADMIN_PASSWORD` from `.env` after the first start** and change the password after the first login.
The seeder does nothing once an active `ADMIN` exists.

### Run the tests

Docker must be running (tests start a throw-away PostgreSQL container; your real database is never touched).

```bash
./mvnw test
```

## Configuration

| Variable | Purpose | Needed |
|---|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | Database login | always |
| `DB_URL` | JDBC URL | production (dev has a default) |
| `CORS_ALLOWED_ORIGINS` | Allowed browser origins, comma separated | production (dev has a default) |
| `SPRING_PROFILES_ACTIVE=prod` | Production profile (secure cookies, proxy headers) | production |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `ADMIN_FULL_NAME` | First admin | first start only |

## Deployment

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): Ubuntu server, PostgreSQL, systemd service, HTTPS with Caddy, daily backups, updates and a security checklist.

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
| `/api/sales/{id}/void` | Cancel a sale made by mistake (shift still open) | admin |
| `/api/returns/lookup` | Find a sale by invoice number for a return | all |
| `/api/returns/exchange` | Exchange items | all |
| `/api/reports/*` | Sales summary, top products, low stock, daily sales, profit | admin |

## Roadmap

- [ ] API documentation (OpenAPI / Swagger)
- [ ] Refund / store credit (currently exchange only)
- [ ] Multiple branches