# POS Backend - Project Overview

This guide explains the purpose and structure of the POS backend, how its main business workflows fit together, and where to look when changing a feature. It is an orientation guide, not a complete API contract.

For installation, environment variables, and the current feature checklist, see the root [README](../README.md).

## What the application does

This project is the backend REST API for a retail point-of-sale system. It manages store users and catalog data, tracks inventory, opens cashier shifts, records sales and payments, supports exchanges, prints receipts, and provides administrative reports. Monetary amounts are represented with `BigDecimal`; amounts are presented in the project as LKR (Rs.).

The application is a Spring Boot service backed by PostgreSQL. It exposes JSON endpoints under `/api`, uses cookie-based HTTP sessions for authentication, and uses Flyway to manage its database schema.

## Technology and runtime

- Java 21 and Spring Boot 4
- Spring MVC for HTTP endpoints
- Spring Security for session authentication, CSRF, CORS, and authorization
- Spring Data JPA / Hibernate for persistence
- PostgreSQL, with Flyway migrations
- Maven for builds and tests
- JUnit and Spring test support, with Testcontainers for PostgreSQL-backed integration tests

`BackendApplication` is the entry point. The default profile reads database settings from environment variables (or the project-root `.env` file when using the configured dotenv integration). The `prod` profile requires explicit database and allowed-origin settings and marks the session cookie `Secure`; see [application.yml](../src/main/resources/application.yml) and [application-prod.yml](../src/main/resources/application-prod.yml).

## How the code is organized

The code is organized by business feature under `com.pos.backend`. Most features separate HTTP controllers, services, repositories, domain entities, and request/response DTOs:

```text
src/main/java/com/pos/backend/
  auth/             login, current-user details, session and login-attempt behavior
  user/             user accounts, roles, password operations, initial admin
  category/         product categories
  product/          catalog, pricing, stock operations
  customer/         customer records
  shift/            cashier shift lifecycle and cash reconciliation
  sale/             checkout, invoices, sale history
  payment/          payment records and payment methods
  receipt/          receipt printing and print audit
  returns/          exchange lookup, return items and exchange workflow
  stockmovement/    inventory movement history
  storesettings/    store and receipt configuration
  report/           administrative sales, stock, and profit reports
  common/           shared security/configuration, exceptions, and utilities

src/main/resources/
  application*.yml
  db/migration/     Flyway schema migrations

src/test/java/com/pos/backend/
  feature tests, shared test fixtures, and Testcontainers setup
```

The usual request path is:

```text
HTTP request -> Controller -> Service -> Repository -> PostgreSQL
                    DTOs       business rules     entities
```

Controllers handle HTTP concerns and pass authenticated user identity and role to services where ownership matters. Services implement business rules and transaction boundaries. Repositories handle database access. Request and response DTOs form the API boundary; JPA entities are not intended to be returned directly.

## Main features and API areas

All routes below are rooted at `/api`. The table lists the principal route families; consult the controllers and DTOs for exact methods, fields, and validation rules.

| Area | Route | Responsibility |
|---|---|---|
| Authentication | `/auth` | Obtain a CSRF token, log in, inspect the current user, and log out |
| Users | `/users` | Create and manage users, deactivate/reactivate accounts, and change or reset passwords |
| Categories | `/categories` | List and maintain product categories |
| Products | `/products` | Browse products, look up by barcode, maintain product data, restock, and adjust stock |
| Customers | `/customers` | Create, search, list, update, deactivate, and reactivate customer records |
| Shifts | `/shifts` | Open, inspect, list, and close cashier shifts |
| Sales | `/sales` | Check out a sale and browse sale history/details |
| Receipts | `/sales/{saleId}/receipt` | Record an original receipt print or reprint |
| Returns/exchanges | `/returns` | Look up an invoice and exchange eligible items |
| Inventory audit | `/stock-movements` | Review stock changes and their recorded reasons |
| Store settings | `/store-settings` | Read or update store and cash-drawer settings |
| Reports | `/reports` | View sales summaries, top products, low-stock products, daily sales, and profit |

The current return workflow is exchange-only: it does not issue a cash refund. The return lookup and exchange endpoints are implemented separately from the sales-history ownership rules because an exchange may be handled by a different cashier.

## Domain and data model

The baseline schema is defined in [V1__init_schema.sql](../src/main/resources/db/migration/V1__init_schema.sql). Its main concepts are:

- **Users and roles:** `users` stores active/inactive accounts and the `ADMIN` or `CASHIER` role.
- **Catalog:** `categories` group `products`. Products hold SKU, barcode, cost/selling prices, current stock, and minimum-stock threshold.
- **Customers:** `customers` may be associated with a sale; a sale can also represent a walk-in customer.
- **Shifts:** `shifts` belong to a user and track opening/closing state and optional cash drawer amounts.
- **Sales:** `sales` belong to the cashier and shift, optionally to a customer, and contain `sale_items` and `payments`.
- **Returns:** `returns` link an original sale to its exchange sale; `return_items` identify the original sale lines and quantities returned.
- **Inventory audit:** `stock_movements` records inventory changes and may reference the related sale or return.
- **Receipts:** `receipt_prints` keep an audit of original prints and reprints.
- **Store configuration:** `store_settings` is constrained to a single store-settings record.
- **Invoice counters:** `invoice_counters` provide daily invoice numbering.

Conceptually, a checkout creates a sale with frozen sale-line details, payment records, and inventory movements. A return links the original sale with the replacement sale and records which original quantities were returned. This preserves the historical sale details even if a product's name or price later changes.

## Important business workflows

### Login and session

1. The client requests `GET /api/auth/csrf` and receives the CSRF cookie.
2. The client sends `POST /api/auth/login` with credentials and the matching `X-XSRF-TOKEN` header.
3. The server creates an authenticated session. Mutating requests must include the CSRF header.
4. Logging in again as the same user expires the previous session. The session idle timeout is one hour.

### Shift and checkout

1. An active cashier opens a shift. Opening cash is required only when the cash drawer is enabled in store settings.
2. Checkout requires an open shift for that cashier.
3. The service loads product prices and costs from the database; the client cannot choose a sale price. It validates active products, quantities, discounts, customer status, and payment totals.
4. The sale, its line items, stock decrements, stock-movement entries, and payments are written in one transaction. If validation or stock reservation fails, the checkout does not partially complete.
5. Invoice numbers use a daily sequence and the `INV-yyyyMMdd-nnnn` format.

At shift close, expected cash is opening cash plus cash payments for that shift. Card/other payments and exchange credit are not drawer cash. Cashiers use blind close: they submit their counted cash without receiving the expected-cash figure; admins can see expected cash and the difference.

### Exchange

1. A cashier looks up the original sale by invoice number.
2. The system checks that the sale is completed and within the seven-day return window, and reports remaining returnable quantities.
3. Return credit is based on the amount actually paid for the original sale line, including its discount.
4. Returned units are restored to stock except when the reason is `DEFECTIVE`.
5. Replacement items are processed through the normal checkout rules. Their total must be at least the return credit, and the customer pays the difference.
6. Return records, replacement sale, and applicable stock changes are committed together.

## Integrity and accounting rules

These invariants are important when modifying the sales or inventory modules:

- Use `BigDecimal` for money calculations.
- Derive selling price and cost from stored product data, not request values.
- Persist sale-line product name, SKU, unit price, and unit cost as historical snapshots.
- Keep checkout, restock, stock adjustment, and exchange operations transactional.
- Use atomic stock updates and reject operations that would result in negative stock.
- Write stock movements for initial stock, restocks, adjustments, sales, and eligible returns.
- Treat returns as a reduction of net sales; do not treat the credited return value as cash received.
- Keep payment amounts consistent with the amount due after exchange credit and calculate cash change separately.

## Security and API behavior

- Authentication is session-based, not bearer-token based.
- CSRF protection is enabled. Include `X-XSRF-TOKEN` on state-changing requests (`POST`, `PUT`, `PATCH`, and `DELETE`).
- CORS is restricted to the configured `app.cors.allowed-origins` values and supports credentialed requests.
- The implemented roles are `ADMIN` and `CASHIER`; some data is deliberately hidden from cashiers, including product cost and expected drawer cash.
- Spring Security route matchers and `@PreAuthorize` annotations both contribute to authorization. Check both before documenting or changing access to a particular endpoint.
- **Authorization note:** the intended class-level `ADMIN` annotation on `UserController` is currently commented out. With the current fallback rule of “authenticated”, user-management routes do not have an `ADMIN` role restriction; verify or correct this before exposing the API.
- Errors for authentication and access denial are returned with HTTP status and a JSON message. The global exception handler handles application and validation errors.

The security rules are configured in [SecurityConfig.java](../src/main/java/com/pos/backend/common/config/SecurityConfig.java); endpoint-level role checks are also present in controllers.

## Database changes

Hibernate validates the schema at startup; it does not create or update tables. Flyway applies migrations from `src/main/resources/db/migration`.

`V1__init_schema.sql` is the current baseline. For future schema changes, add a new sequential migration (for example `V2__...sql`) rather than editing a migration already applied to a database.

## Tests and verification

Tests are under `src/test/java/com/pos/backend`:

- Unit tests cover focused logic such as payment planning, return-credit calculation, and role-based product-cost visibility.
- Integration tests cover checkout, exchanges/returns, and shift closing against PostgreSQL via Testcontainers.
- Shared test data and integration-test setup are in `TestData`, `AbstractIntegrationTest`, and `TestcontainersConfiguration`.

Run the test suite with `./mvnw test` from the repository root. Docker must be available for Testcontainers-backed tests. For prerequisites and local database setup, follow the root [README](../README.md).

## Suggested code-reading paths

- **First startup:** `BackendApplication` -> `application.yml` -> `FirstAdminSeeder`
- **Authentication:** `AuthController` -> `AuthService` -> `SecurityConfig`
- **Checkout:** `SaleController` -> `SaleService` -> `PaymentPlanner` and `StockMovementService`
- **Exchange:** `ReturnController` -> `ReturnService` -> `SaleService`
- **Inventory maintenance:** `ProductController` -> `ProductService` -> `StockMovementService`
- **Shift close:** `ShiftController` -> `ShiftService` -> `PaymentRepository`
- **Schema:** JPA entity in the relevant feature package -> Flyway migration in `db/migration`
