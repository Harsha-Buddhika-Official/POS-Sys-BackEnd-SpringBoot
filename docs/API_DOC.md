# POS System — REST API Documentation

**Project:** Retail Point of Sale (POS) System  
**API Type:** RESTful API  
**Backend:** Java 21, Spring Boot 4  
**Database:** PostgreSQL  
**Currency:** LKR (Rs.)  
**API Base URL:** `http://localhost:8080`  
**Documentation Version:** 1.0

---

## 1. Introduction

The POS System REST API provides the backend services required to operate a retail Point of Sale application.

It supports user authentication, product and inventory management, cashier shift operations, sales processing, payment handling, receipt generation, returns and exchanges, and business reporting.

The API follows a layered architecture, separating HTTP request handling, business logic, and database operations.

### 1.1 Core Capabilities

- Session-based authentication with CSRF protection.
- Role-based access control for administrators and cashiers.
- User, category, product, and customer management.
- Automated SKU and barcode generation.
- Inventory restocking and stock adjustments.
- Stock movement tracking and audit history.
- Cashier shift management.
- Atomic sales checkout and split payments.
- Receipt printing and reprinting.
- Sale returns and exchanges.
- Administrative sales and inventory reports.

### 1.2 User Roles

| Role | Description |
|---|---|
| ADMIN | Store owner or administrator with access to administrative operations. |
| CASHIER | Employee responsible for daily POS operations, including shifts and sales. |

The API enforces role-based authorization. Access to administrative resources and sensitive financial information is restricted.

---

## 2. API Conventions

### 2.1 Base URL

All API endpoints are accessed through the following base URL:

`http://localhost:8080`

Example:

`http://localhost:8080/api/products`

### 2.2 Request Format

The API accepts JSON request bodies for operations that require input data.

**Content-Type:**

`application/json`

**Example:**

```http
POST /api/example
Content-Type: application/json
```

### 2.3 Response Format

Responses are returned in JSON format where applicable.

The exact response envelope depends on the implemented controller response DTO.

### 2.4 Data Types

| Data Type | Description |
|---|---|
| UUID | Unique identifier for database entities. |
| String | Text-based values. |
| Integer | Whole-number values, such as stock quantities. |
| BigDecimal | Monetary values and decimal calculations. |
| Boolean | True or false values. |
| LocalDateTime / Timestamp | Date and time values. |
| Enum | Values restricted to predefined options. |

### 2.5 Monetary Values

All monetary values are represented using decimal precision.

The backend uses Java `BigDecimal` for monetary calculations to avoid floating-point precision errors.

All monetary values are denominated in Sri Lankan Rupees (LKR).

Example:

```json
{
  "unitPrice": 1250.00,
  "discount": 100.00,
  "total": 1150.00
}
```

**Important:** Product prices and costs are retrieved from the database. Clients must not be trusted to provide authoritative product prices or cost values during checkout.

---

## 3. Authentication and Session Management

The API uses session-based authentication with CSRF protection.

Authentication is managed through HTTP session cookies rather than stateless bearer-token authentication.

### 3.1 Authentication Workflow

The client must complete the following steps before accessing protected endpoints.

#### Step 1 — Obtain CSRF Token

**Endpoint**

`GET /api/auth/csrf`

**Access:** Public

Obtains a CSRF token and sets the `XSRF-TOKEN` cookie.

#### Step 2 — Login

**Endpoint**

`POST /api/auth/login`

**Access:** Public

**Request Body**

```json
{
  "username": "owner",
  "password": "your_password"
}
```

**Headers**

```http
Content-Type: application/json
X-XSRF-TOKEN: <csrf-token>
```

After successful authentication, the server creates an authenticated session and returns the session cookie (`JSESSIONID`).

Only one active session is permitted per user. Logging in from another device terminates the user's previous session.

#### Step 3 — Access Protected Endpoints

The client must automatically include the session cookie with subsequent requests.

For every state-changing request, the client must also provide the CSRF token.

Required methods:

- POST
- PUT
- PATCH
- DELETE

**Required Header**

```http
X-XSRF-TOKEN: <csrf-token>
```

#### Step 4 — Get Current User

**Endpoint**

`GET /api/auth/me`

**Access:** Authenticated users

Returns the currently authenticated user's information.

#### Step 5 — Logout

**Endpoint**

`POST /api/auth/logout`

**Access:** Authenticated users

Terminates the current authenticated session.

**Session Configuration**

| Property | Behaviour |
|---|---|
| Authentication | Session-based |
| Session cookie | JSESSIONID |
| CSRF cookie | XSRF-TOKEN |
| CSRF header | X-XSRF-TOKEN |
| Idle timeout | 1 hour |
| Concurrent sessions | One active session per user |

---

## 4. API Modules and Endpoints

This section groups endpoints according to their business responsibilities.

### 4.1 Authentication API

**Base Path:** `/api/auth`

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/csrf` | Obtain CSRF token | Public |
| POST | `/login` | Authenticate user | Public |
| GET | `/me` | Retrieve current user | Authenticated |
| POST | `/logout` | Terminate session | Authenticated |

### 4.2 User Management API

**Base Path:** `/api/users`

Provides administrative functionality for managing system users.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/users` | Retrieve users | ADMIN |
| POST | `/api/users` | Create a user | ADMIN |
| GET | `/api/users/{id}` | Retrieve a user by ID | ADMIN |
| PUT | `/api/users/{id}` | Update user information | ADMIN |
| DELETE | `/api/users/{id}` | Delete a user, if supported by business rules | ADMIN |
| PATCH | `/api/users/{id}/reset-password` | Reset user password | ADMIN |

**Business Rules**

- Usernames must be unique.
- Usernames must contain 3–50 permitted characters.
- Passwords must satisfy the configured password validation rules.
- Supported roles are `ADMIN` and `CASHIER`.
- Passwords must never be returned in API responses.
- User creation and role changes are restricted to administrators.

*Note: The exact HTTP methods and subpaths must be confirmed against the user controller.*

### 4.3 Category Management API

**Base Path:** `/api/categories`

Provides category management functionality.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/categories` | Retrieve categories | ADMIN, CASHIER |
| GET | `/api/categories/{id}` | Retrieve category details | ADMIN, CASHIER |
| POST | `/api/categories` | Create a category | ADMIN |
| PUT | `/api/categories/{id}` | Update a category | ADMIN |
| DELETE | `/api/categories/{id}` | Delete or deactivate a category, if supported | ADMIN |

**Business Rules**

- Category modifications are restricted to administrators.
- Category information is available to both administrators and cashiers.
- Category deletion must respect existing product relationships and database constraints.

### 4.4 Product Management API

**Base Path:** `/api/products`

Provides product management and inventory-related operations.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/products` | Retrieve products | ADMIN, CASHIER |
| GET | `/api/products/{id}` | Retrieve product details | ADMIN, CASHIER |
| POST | `/api/products` | Create a product | ADMIN |
| PUT | `/api/products/{id}` | Update product details | ADMIN |
| PATCH | `/api/products/{id}/deactivate` | Deactivate a product, if implemented | ADMIN |
| PATCH | `/api/products/{id}/reactivate` | Reactivate a product, if implemented | ADMIN |
| POST | `/api/products/{id}/restock` | Restock a single product | ADMIN |
| POST | `/api/products/restock` | Perform bulk restocking | ADMIN |
| POST | `/api/products/{id}/adjust-stock` | Adjust product stock, if implemented | ADMIN |

**Business Rules**

- SKU and barcode values are generated by the backend.
- New products are created with an initial `ACTIVE` status.
- Product creation requests must not control SKU, barcode, or status.
- Cost price and selling price are stored using decimal precision.
- Stock changes must be performed through authorized inventory operations.
- Stock changes are recorded in the stock movement history.
- Deactivated products must not be treated as available products for new sales.

### 4.5 Customer Management API

**Base Path:** `/api/customers`

Provides customer information management.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/customers` | Retrieve customers | ADMIN, CASHIER |
| GET | `/api/customers/{id}` | Retrieve customer details | ADMIN, CASHIER |
| POST | `/api/customers` | Create a customer | ADMIN |
| PUT | `/api/customers/{id}` | Update customer details | ADMIN |
| DELETE | `/api/customers/{id}` | Delete a customer, if supported | ADMIN |

**Business Rules**

- Customer information may include name, phone number, email address, and physical address.
- Customer association with a sale is optional.
- Customer modifications are restricted to administrators.

### 4.6 Stock Movement API

**Base Path:** `/api/stock-movements`

Provides an auditable history of inventory changes.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/stock-movements` | Retrieve stock movement history | ADMIN |
| GET | `/api/stock-movements/{id}` | Retrieve a movement record, if implemented | ADMIN |

**Business Rules**

Stock movements are generated by inventory-related business operations, including:

- Sales.
- Returns.
- Sale voids.
- Restocking.
- Manual stock adjustments.

Historical stock movement records must not be silently deleted or modified.

### 4.7 Store Settings API

**Base Path:** `/api/store-settings`

Manages store-level configuration.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/store-settings` | Retrieve store settings | ADMIN, CASHIER |
| PUT | `/api/store-settings` | Update store settings | ADMIN |

Supported configuration includes:

- Store information.
- Receipt footer.
- Cash drawer enabled/disabled setting.

### 4.8 Shift Management API

**Base Path:** `/api/shifts`

Manages cashier working shifts and cash drawer reconciliation.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/shifts` | Retrieve shifts | ADMIN: all, CASHIER: own |
| GET | `/api/shifts/{id}` | Retrieve shift details | ADMIN: all, CASHIER: own |
| POST | `/api/shifts/open` | Open a new shift | ADMIN, CASHIER |
| POST | `/api/shifts/{id}/close` | Close an active shift | ADMIN, CASHIER |

**Business Rules**

- A user may have only one open shift at a time.
- A new shift cannot be opened while the user's previous shift remains open.
- Shift closing records the closing cash amount.
- Expected cash is calculated using cash payments only.
- Card and other payment methods are excluded from cash drawer reconciliation.
- Voided sales and returned item values are excluded from the cash calculation.
- Cashiers must not receive the expected cash amount in shift-close responses.
- Administrators may access the complete shift information.

### 4.9 Sales API

**Base Path:** `/api/sales`

Provides sales checkout and transaction history.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/sales` | Retrieve sales history | ADMIN: all, CASHIER: own |
| GET | `/api/sales/{id}` | Retrieve sale details | ADMIN: all, CASHIER: own |
| POST | `/api/sales` | Process checkout | ADMIN, CASHIER |
| POST | `/api/sales/{id}/void` | Void a sale | ADMIN |

**Checkout Capabilities**

- Multiple products in a single transaction.
- Per-item discounts.
- Sale-level discounts.
- Cash, card, and other payment methods.
- Split payments.
- Cash change calculation.
- Automatic invoice number generation.

**Business Rules**

- A sale must be associated with a valid shift.
- Product prices are retrieved from the database.
- Product costs are retrieved from the database.
- Stock quantities are updated atomically.
- Sale processing is transactional.
- Insufficient stock prevents checkout.
- Sale items retain a snapshot of product name, SKU, selling price, and cost at the time of sale.
- A sale cannot be voided by a cashier.
- Administrators can void a sale only while its associated shift remains open.
- Concurrent attempts to void the same sale are protected using database row locking.

### 4.10 Receipt API

**Base Path:** `/api/sales/{id}/receipt`

Provides original receipt generation and receipt reprinting.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/sales/{id}/receipt` | Generate or retrieve a receipt | ADMIN: all, CASHIER: own |

**Business Rules**

- Receipts are generated using the sale's stored transaction information.
- Original printing and reprinting are supported.
- Reprint activity is recorded in the print audit.
- Users cannot access receipts belonging to sales outside their permitted scope.

*The actual response format (JSON, HTML, or PDF) must be confirmed from the receipt controller.*

### 4.11 Returns and Exchanges API

**Base Path:** `/api/returns`

Provides return lookup and exchange functionality.

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/returns/lookup` | Find a sale using an invoice number | ADMIN, CASHIER |
| POST | `/api/returns/exchange` | Process an exchange | ADMIN, CASHIER |

**Business Rules**

- Exchanges are permitted within a seven-day window.
- The original sale must be identifiable.
- Returned quantities cannot exceed the quantity originally sold, after accounting for previous returns.
- Defective products are not added back into available inventory.
- Exchange processing is transactional.
- The current implementation supports exchanges rather than standalone cash refunds or store credit.

### 4.12 Reports API

**Base Path:** `/api/reports`

Provides administrative reporting and business analytics.

**Access:** ADMIN only.

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/reports/sales-summary` | Retrieve sales summary |
| GET | `/api/reports/top-products` | Retrieve top-selling products |
| GET | `/api/reports/low-stock` | Retrieve low-stock products |
| GET | `/api/reports/daily-sales` | Retrieve daily sales information |
| GET | `/api/reports/profit` | Retrieve profit information |

*These paths represent the documented report categories. Confirm the exact paths and supported query parameters against the report controller.*

---

## 5. Transaction and Inventory Integrity

The API is designed to preserve transactional consistency and prevent inventory-related race conditions.

### 5.1 Atomic Transactions

The following operations execute within database transactions:

- Sales checkout.
- Product restocking.
- Returns and exchanges.
- Sale voiding.

If any required operation fails, the transaction is rolled back.

This prevents partially completed business operations.

### 5.2 Stock Concurrency Protection

Inventory modifications use atomic SQL updates.

This prevents concurrent checkout requests from overselling the same product.

### 5.3 Historical Data Preservation

Sale items preserve product details at the time of purchase.

This ensures that historical invoices remain accurate even if product information changes later.

Stock movements are maintained as an audit history.

### 5.4 Financial Calculation Rules

The system follows these financial rules:

- Net sales are calculated as sale totals minus the value of returned items.
- Received payments must reconcile with the net sales value.
- Cash drawer reconciliation considers cash payments only.
- Card and other payment methods do not contribute to physical cash drawer totals.

---

## 6. Authorization Matrix

The following matrix summarizes access to the API modules.

| Module | ADMIN | CASHIER |
|---|---|---|
| Authentication | Yes | Yes |
| User management | Full | No |
| Categories | Read / Write | Read |
| Products | Read / Write | Read |
| Stock movements | Full | No |
| Customers | Read / Write | Read |
| Store settings | Read / Write | Read |
| Shifts | All shifts | Own shifts |
| Sales | All sales | Own sales |
| Receipts | All sales | Own sales |
| Sale voiding | Yes | No |
| Returns lookup | Yes | Yes |
| Exchanges | Yes | Yes |
| Reports | Yes | No |

Sensitive financial information is additionally restricted at the response DTO level.

In particular, cashiers must never receive product cost prices or expected cash values at shift closing.

---

## 7. Error Handling

The API should return meaningful HTTP status codes when requests fail.

The following table describes the expected HTTP semantics. The exact error response structure must be verified against the global exception handler.

| HTTP Status | Meaning | Typical Scenario |
|---|---|---|
| 200 OK | Request completed successfully | Successful retrieval or update |
| 201 Created | Resource created successfully | Product or user creation |
| 204 No Content | Successful operation without a response body | Resource deletion |
| 400 Bad Request | Invalid request | Validation failure |
| 401 Unauthorized | Authentication required or failed | Invalid login or expired session |
| 403 Forbidden | Access denied | Insufficient permissions or CSRF failure |
| 404 Not Found | Resource not found | Invalid product or sale ID |
| 409 Conflict | Business rule conflict | Insufficient stock or invalid shift state |
| 500 Internal Server Error | Unexpected server error | Unhandled server-side failure |

### 7.1 Validation Errors

Request DTOs enforce validation rules before business operations are executed.

Examples include:

- Required fields.
- Maximum string lengths.
- Positive monetary amounts where required.
- Valid UUID values.
- Valid quantities.
- Password length and username format restrictions.

### 7.2 Security Considerations

In production, internal exception details and sensitive implementation information must not be exposed to API clients.

---

## 8. Database and Business Constraints

The API operates on a PostgreSQL database managed through Flyway migrations.

Important database-level rules include:

- Unique product SKU.
- Unique invoice numbers.
- Foreign-key relationships between business entities.
- Positive sale item quantities.
- Returned quantity cannot exceed sold quantity.
- Sale totals must satisfy the defined discount calculation.
- A user cannot have multiple open shifts.
- Stock movement history is retained.

Hibernate schema management is configured to validate the database structure rather than generate or modify production tables.

---

## 9. Production and Security Considerations

The API supports a dedicated production profile.

Production deployment must consider:

- HTTPS enforcement.
- Secure session cookies.
- Appropriate reverse-proxy configuration.
- Correct CORS origin configuration.
- Secure database credentials.
- Removal of first-admin seeding credentials after initialization.
- Regular PostgreSQL backups.
- Protection against CSRF and unauthorized access.
- Avoiding exposure of internal exception details.

For detailed deployment instructions, refer to:

`docs/DEPLOYMENT.md`

---

## 10. Known Limitations and Future Enhancements

The following capabilities are outside the current MVP scope:

| Feature | Current Status |
|---|---|
| Cash refunds | Not implemented |
| Store credit | Not implemented |
| Multiple store branches | Not implemented |
| Offline-first synchronization | Planned for future development |
| OpenAPI / Swagger documentation | Planned |

---

## 11. API Documentation Maintenance

This document should be maintained alongside backend development.

Whenever a new endpoint is introduced or an existing endpoint changes, the documentation should be updated to include:

1. HTTP method and endpoint path.
2. Authentication and authorization requirements.
3. Request headers and parameters.
4. Request body schema.
5. Successful response schema.
6. Possible error responses.
7. Relevant business rules.

The implementation remains the source of truth. Documentation must reflect actual controller mappings, DTO definitions, service behaviour, and security configuration.

---

**End of API Documentation**

**Project:** POS System — Backend  
**Currency:** Sri Lankan Rupees (LKR)  
**Architecture:** Controller → Service → Repository  
**Database:** PostgreSQL with Flyway migrations