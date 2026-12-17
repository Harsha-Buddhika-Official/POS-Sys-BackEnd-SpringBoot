# POS System: Backend

REST API for a retail Point of Sale system. Currency: LKR (Rs.).

> **Status:** Work in progress. Not ready for production use.

## Tech Stack

- Java 21, Spring Boot 4, Spring Security 7, Hibernate 7
- PostgreSQL with Flyway migrations
- Maven

## Features

- [x] Session-based authentication with CSRF protection
- [x] Roles: `ADMIN` (owner) and `CASHIER`
- [x] User, category, product and customer management
- [x] Auto-generated SKU and barcode
- [x] Restock (single and bulk) with stock movement history
- [x] Cashier shifts with optional cash drawer counting
- [ ] Store settings API
- [ ] Sales and payments
- [ ] Returns (exchange only)
- [ ] Receipts and reports
- [ ] Automated tests
- [ ] Offline-first desktop app (Phase 2)

## Architecture

Package-by-feature with layers: `Controller -> Service -> Repository`.

```
src/main/java/com/pos/backend/
├── auth/  user/  category/  product/  customer/
├── shift/  stockmovement/  storesettings/
└── common/   (config, exception, util)
```

## Getting Started

### Prerequisites

- JDK 21
- PostgreSQL 13+

### Setup

1. Create the database:
   ```sql
   CREATE DATABASE pos;
   ```
2. Create a `.env` file in the project root:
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

1. `GET /api/auth/csrf`
2. `POST /api/auth/login` with `username`, `password` and the `X-XSRF-TOKEN` header
3. Send the `X-XSRF-TOKEN` header on every `POST`, `PUT`, `PATCH` and `DELETE`

## API Overview

| Path | Purpose |
|---|---|
| `/api/auth` | Login, logout, current user |
| `/api/users` | User management |
| `/api/categories` | Categories |
| `/api/products` | Products and restock |
| `/api/stock-movements` | Stock history |
| `/api/customers` | Customers |
| `/api/shifts` | Cashier shifts |