# POS System: Backend

REST API for a retail Point of Sale system. Currency: LKR (Rs.).

> **Status:** Work in progress. Not ready for production use.

## Tech Stack

- Java 21, Spring Boot 4, Spring Security 7, Hibernate 7
- PostgreSQL with Flyway migrations
- Maven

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
- [ ] Sale void/cancel
- [ ] Hide expected cash from cashiers at shift close (blind close)
- [ ] Automated tests
- [ ] Offline-first desktop app (Phase 2)

## Architecture

Package-by-feature with layers: `Controller -> Service -> Repository`.
Entities never leave the service layer; DTOs are used for requests and responses.

```
src/main/java/com/pos/backend/
├── auth/  user/  category/  product/  customer/
├── shift/  stockmovement/  storesettings/
├── sale/  payment/  receipt/  returns/
└── common/   (config, exception, util)
```

Key rules:
- Money uses `BigDecimal`; prices always come from the database, never from the request.
- Checkout, restock and returns run in a single database transaction (all or nothing).
- Stock is changed only by atomic SQL updates, so two cashiers can never oversell.
- Applied Flyway migrations are never edited; changes go in a new `V` file.

## Getting Started

### Prerequisites

- JDK 21
- PostgreSQL 13+

### Setup

1. Create the database:
   ```sql
   CREATE DATABASE pos;
   ```
2. Create a `.env` file in the project root (it is git-ignored):
   ```
   DB_USERNAME=your_db_user
   DB_PASSWORD=your_db_password
   ```
3. Run the application (Flyway creates the tables):
   ```bash
   ./mvnw spring-boot:run
   ```

The API runs at `http://localhost:8080`.

> A first-admin seeder is not implemented yet. The first `ADMIN` user must be inserted manually with a BCrypt password hash.

## Authentication

1. `GET /api/auth/csrf` (sets the `XSRF-TOKEN` cookie)
2. `POST /api/auth/login` with `username`, `password` and the `X-XSRF-TOKEN` header
3. Send the `X-XSRF-TOKEN` header on every `POST`, `PUT`, `PATCH` and `DELETE`

The session cookie (`JSESSIONID`) is sent automatically. Idle timeout: 1 hour.

## API Overview

| Path | Purpose |
|---|---|
| `/api/auth` | Login, logout, current user |
| `/api/users` | User management (admin) |
| `/api/categories` | Categories |
| `/api/products` | Products, restock, stock adjustment |
| `/api/stock-movements` | Stock history (admin) |
| `/api/customers` | Customers |
| `/api/store-settings` | Store details and cash drawer setting |
| `/api/shifts` | Cashier shifts |
| `/api/sales` | Checkout and sales history |
| `/api/sales/{id}/receipt` | Print / reprint a receipt |

## Roadmap

1. Returns / exchanges
2. Reports
3. First-admin seeder, production hardening (HTTPS, secure cookies), tests
4. React frontend