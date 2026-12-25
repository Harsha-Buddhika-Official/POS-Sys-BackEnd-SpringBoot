# POS Backend API

This document describes the HTTP contract implemented by the POS backend controllers and security configuration. It is not an OpenAPI-generated specification; where behavior is conditional or a known implementation gap exists, it is called out explicitly.

## API at a glance

| Property | Contract |
|---|---|
| Base URL (local) | `http://localhost:8080` |
| API prefix | `/api` |
| Payload format | JSON (`application/json`) |
| Authentication | Cookie-based HTTP session (`JSESSIONID`) |
| CSRF protection | Cookie token (`XSRF-TOKEN`) echoed in `X-XSRF-TOKEN` for state-changing requests |
| Roles | `ADMIN`, `CASHIER` |
| Versioning | No explicit URL, header, or query-parameter versioning is implemented |
| OpenAPI / Swagger | No OpenAPI specification or Swagger UI is configured |

Unless stated otherwise, IDs are UUIDs. Report dates use `yyyy-MM-dd`. Timestamps are Java `LocalDateTime` values serialized in ISO-8601 form without a timezone offset; clients should not interpret them as UTC unless the deployment defines that convention separately. Monetary values are JSON numbers backed by Java `BigDecimal`; the project presents amounts as LKR (Rs.).

## Authentication and request security

The API uses server-side sessions, not bearer tokens. The browser/client must preserve cookies across requests.

### Login sequence

1. Request `GET /api/auth/csrf`. The server returns `204 No Content` and sets an `XSRF-TOKEN` cookie.
2. Send `POST /api/auth/login` with a `LoginRequest` JSON body and the token in `X-XSRF-TOKEN`.
3. Preserve the returned `JSESSIONID` and the refreshed CSRF cookie. Send both cookies on subsequent requests.
4. Send `X-XSRF-TOKEN` on every `POST`, `PUT`, `PATCH`, and `DELETE` request, including logout.
5. Use `GET /api/auth/me` to check whether the current session is still valid.
6. Send `POST /api/auth/logout` to invalidate the session. A successful logout returns `204 No Content`.

Example:

```http
GET /api/auth/csrf
```

The response body is empty. Read the `XSRF-TOKEN` cookie and use its value:

```http
POST /api/auth/login
Content-Type: application/json
X-XSRF-TOKEN: <token>
Cookie: XSRF-TOKEN=<token>

{
  "username": "owner",
  "password": "your-password"
}
```

On successful login, the response body is an `AuthUserResponse`; the server establishes a session and rotates the CSRF token. Only one active session is allowed per user. A new login expires that user's previous session. The configured idle timeout is one hour.

Five failed login attempts lock the username for 15 minutes. Passwords longer than 72 UTF-8 bytes are rejected by the authentication service even though the login DTO accepts up to 128 characters. The lockout state is held in application memory, so it is per running application process and is not shared between instances.

### CORS and transport

CORS is enabled for the configured allowed origins under `/api/**`, with credentials and the methods `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, and `OPTIONS`. Allowed request headers are `Content-Type`, `Accept`, and `X-XSRF-TOKEN`. In the production profile the session cookie is marked `Secure`; TLS termination is expected at the configured reverse proxy.

Only `/api/auth/login` and `/api/auth/csrf` are explicitly public. Protected endpoints return `401` when there is no valid session. A missing or invalid CSRF token returns `403`.

## Endpoint inventory

`Auth` below means any authenticated user; `Admin` means the `ADMIN` role. “Owner or Admin” means a cashier can access only their own record and an admin can access any user's record. All request bodies listed as DTOs use `Content-Type: application/json`.

No `DELETE` endpoint is currently exposed; `DELETE` is listed in the CSRF/CORS policy for consistency with state-changing methods.

### Authentication — `/api/auth`

| Method and path | Access | Request | Success |
|---|---|---|---|
| `GET /api/auth/csrf` | Public | None | `204`; sets `XSRF-TOKEN` |
| `POST /api/auth/login` | Public; CSRF required | `LoginRequest` | `200 AuthUserResponse`; sets session cookie |
| `GET /api/auth/me` | Auth | None | `200 AuthUserResponse` |
| `POST /api/auth/logout` | Auth; CSRF required | None | `204`; invalidates session and deletes `JSESSIONID` |

### Users — `/api/users`

**Important authorization gap:** the controller's class-level `ADMIN` restriction is commented out, and the security configuration falls back to “authenticated” for these routes. Therefore, every authenticated role currently has access to the user-management endpoints below, except that `PATCH /me/password` is explicitly authenticated as well. This includes operations that can create or promote users, reset other users' passwords, and deactivate accounts. Do not treat this API as admin-only until authorization is corrected.

| Method and path | Current access | Request | Success |
|---|---|---|---|
| `POST /api/users` | Auth | `UserCreateRequest` | `201 UserResponse`; `Location` points to the new user |
| `GET /api/users` | Auth | None | `200 UserResponse[]` |
| `GET /api/users/{id}` | Auth | `id` UUID | `200 UserResponse` |
| `PUT /api/users/{id}` | Auth | `id` UUID, `UserUpdateRequest` | `200 UserResponse` |
| `PATCH /api/users/{id}/deactivate` | Auth | `id` UUID; no body | `204` |
| `PATCH /api/users/{id}/reactivate` | Auth | `id` UUID; no body | `204` |
| `PATCH /api/users/{id}/reset-password` | Auth | `id` UUID, `ResetPasswordRequest` | `204` |
| `PATCH /api/users/me/password` | Auth | `ChangePasswordRequest` | `204` |

There is no `DELETE /api/users/{id}` endpoint. Passwords are not included in `UserResponse`.

### Categories — `/api/categories`

Read operations require authentication. Writes are restricted to admins by the security URL rules.

| Method and path | Access | Request | Success |
|---|---|---|---|
| `POST /api/categories` | Admin | `CategoryRequest` | `201 CategoryResponse` |
| `GET /api/categories` | Auth | None | `200 CategoryResponse[]` |
| `GET /api/categories/active` | Auth | None | `200 CategoryResponse[]` |
| `GET /api/categories/{id}` | Auth | `id` UUID | `200 CategoryResponse` |
| `PUT /api/categories/{id}` | Admin | `id` UUID, `CategoryRequest` | `200 CategoryResponse` |
| `PATCH /api/categories/{id}/deactivate` | Admin | `id` UUID; no body | `204` |
| `PATCH /api/categories/{id}/reactivate` | Admin | `id` UUID; no body | `204` |

Status changes use dedicated `PATCH` operations; category create/update requests do not accept a status field.

### Products and inventory — `/api/products`

Authenticated users can read products. Cost price is included only for admins; for cashiers it is omitted from JSON. Product writes and inventory adjustments require admin access.

| Method and path | Access | Request | Success |
|---|---|---|---|
| `POST /api/products` | Admin | `ProductCreateRequest` | `201 ProductResponse`; `Location` points to the new product |
| `GET /api/products` | Auth | Optional `categoryId` UUID | `200 ProductResponse[]` |
| `GET /api/products/in-stock` | Auth | Optional `categoryId` UUID | `200 ProductResponse[]` |
| `GET /api/products/sellable` | Auth | Optional `categoryId` UUID | `200 ProductResponse[]` |
| `GET /api/products/barcode/{barcode}` | Auth | `barcode` path value | `200 ProductResponse` |
| `GET /api/products/{id}` | Auth | `id` UUID | `200 ProductResponse` |
| `PUT /api/products/{id}` | Admin | `id` UUID, `ProductUpdateRequest` | `200 ProductResponse` |
| `PATCH /api/products/{id}/restock` | Admin | `id` UUID, `RestockRequest` | `200 ProductResponse` |
| `POST /api/products/restock` | Admin | `BulkRestockRequest` | `200 ProductResponse[]` |
| `PATCH /api/products/{id}/adjust-stock` | Admin | `id` UUID, `StockAdjustmentRequest` | `200 ProductResponse` |
| `PATCH /api/products/{id}/deactivate` | Admin | `id` UUID; no body | `204` |
| `PATCH /api/products/{id}/reactivate` | Admin | `id` UUID; no body | `204` |

SKU and barcode are generated by the server. Product creation/update do not accept stock changes through the update payload: initial stock is accepted only at creation, and subsequent changes use restock, adjustment, sale, or exchange operations.

### Customers — `/api/customers`

Any authenticated user can create and read customers. Updates and status changes require an admin.

| Method and path | Access | Request | Success |
|---|---|---|---|
| `POST /api/customers` | Auth | `CustomerRequest` | `201 CustomerResponse`; `Location` points to the new customer |
| `GET /api/customers` | Auth | Optional `search` string | `200 CustomerResponse[]` |
| `GET /api/customers/active` | Auth | None | `200 CustomerResponse[]` |
| `GET /api/customers/{id}` | Auth | `id` UUID | `200 CustomerResponse` |
| `PUT /api/customers/{id}` | Admin | `id` UUID, `CustomerRequest` | `200 CustomerResponse` |
| `PATCH /api/customers/{id}/deactivate` | Admin | `id` UUID; no body | `204` |
| `PATCH /api/customers/{id}/reactivate` | Admin | `id` UUID; no body | `204` |

Without `search`, `GET /api/customers` returns all customers, including inactive records. With a nonblank `search`, it returns active customers matching name or phone.

### Shifts — `/api/shifts`

| Method and path | Access | Request | Success |
|---|---|---|---|
| `POST /api/shifts` | Auth; opens the caller's shift | `OpenShiftRequest` | `201 ShiftResponse`; `Location` points to the shift |
| `GET /api/shifts/current` | Auth; caller's shift | None | `200 ShiftResponse`, or `204` if none is open |
| `GET /api/shifts/mine` | Auth; caller's history | None | `200 ShiftResponse[]` |
| `GET /api/shifts` | Admin | None | `200 ShiftResponse[]` |
| `GET /api/shifts/open` | Admin | None | `200 ShiftResponse[]` |
| `GET /api/shifts/{id}` | Owner or Admin | `id` UUID | `200 ShiftResponse` |
| `PATCH /api/shifts/{id}/close` | Owner or Admin | `id` UUID, `CloseShiftRequest` | `200 ShiftResponse` |

The open operation is `POST /api/shifts` (not `/api/shifts/open`). A user may have only one open shift. `openingCash` is required when the store's cash drawer is enabled; otherwise it may be omitted or `null`. At close, `closingCash` is required only for a shift that tracks drawer cash. Expected cash and cash difference are withheld from cashier responses and returned to admins when cash tracking applies.

### Sales and receipts — `/api/sales`

| Method and path | Access | Request | Success |
|---|---|---|---|
| `POST /api/sales` | Auth; caller must have an open shift | `CreateSaleRequest` | `201 SaleResponse`; `Location` points to the sale |
| `GET /api/sales` | Auth; admins see all, cashiers see own | `page` (default `0`), `size` (default `20`) | `200 PagedModel<SaleSummaryResponse>` |
| `GET /api/sales/{id}` | Owner or Admin | `id` UUID | `200 SaleResponse` |
| `PATCH /api/sales/{id}/void` | Admin | `id` UUID, `VoidSaleRequest` | `200 SaleResponse` |
| `POST /api/sales/{saleId}/receipt` | Owner or Admin | `saleId` UUID; no body | `200 ReceiptResponse` |

Sale listing is newest-first. `page` is zero-based and negative values are treated as zero; `size` is clamped to `1..100`.

Voiding is implemented. It is allowed only for a completed sale whose shift is still open, with no returned items, and which is not itself an exchange sale. The operation marks the sale `VOIDED`, records the reason and actor, and attempts to restore its stock transactionally. See the schema compatibility warning under [Known contract and implementation caveats](#known-contract-and-implementation-caveats).

The receipt endpoint returns JSON for the client to render/print; it does not return a PDF or HTML document. The first print is `ORIGINAL`; subsequent prints are `REPRINT`, and each print is audited.

### Returns and exchanges — `/api/returns`

| Method and path | Access | Request | Success |
|---|---|---|---|
| `GET /api/returns/lookup` | Auth | Required `invoiceNo` query parameter | `200 ReturnLookupResponse` |
| `POST /api/returns/exchange` | Auth | `CreateExchangeRequest` | `201 ReturnResponse` |

Lookup is by invoice number and may be performed by a cashier other than the original seller. Exchanges are limited to completed sales within seven days, cannot return more units than remain returnable, and do not issue cash refunds. Returned value is applied as credit to replacement items; the replacement total must be at least the credit. `DEFECTIVE` items are not restocked.

### Stock movement history — `/api/stock-movements`

| Method and path | Access | Request | Success |
|---|---|---|---|
| `GET /api/stock-movements` | Admin | Optional `productId`; `page` (default `0`); `size` (default `20`) | `200 PagedModel<StockMovementResponse>` |

Results are newest-first. `page` is zero-based and negative values are treated as zero; `size` is clamped to `1..100`. There is no endpoint to create or delete a movement directly; records are produced by business operations.

### Store settings — `/api/store-settings`

| Method and path | Access | Request | Success |
|---|---|---|---|
| `GET /api/store-settings` | Auth | None | `200 StoreSettingsResponse` |
| `PUT /api/store-settings` | Admin | `StoreSettingsRequest` | `200 StoreSettingsResponse` |

### Reports — `/api/reports`

All report endpoints require `ADMIN`. The `from` and `to` dates are required, use `yyyy-MM-dd`, and are inclusive. The range must be ordered and at most 366 days.

| Method and path | Access | Request | Success |
|---|---|---|---|
| `GET /api/reports/sales-summary` | Admin | Required `from`, `to` | `200 SalesSummaryResponse` |
| `GET /api/reports/top-products` | Admin | Required `from`, `to`; `limit` (default `10`, clamped `1..100`) | `200 TopProductResponse[]` |
| `GET /api/reports/low-stock` | Admin | None | `200 LowStockResponse[]` |
| `GET /api/reports/daily-sales` | Admin | Required `from`, `to` | `200 DailySalesResponse[]` |
| `GET /api/reports/profit` | Admin | Required `from`, `to` | `200 ProfitReportResponse` |

`daily-sales` returns one entry for each date in the requested range, including dates with no sales. Sales totals are reported net of return credit where the response defines net sales.

## Request and response contracts

DTOs are the JSON contract; JPA entities are not exposed directly. Request DTOs validate malformed or invalid input and return `400`. Java records used for nested sale/exchange payloads are immutable; most bean-style request/response DTOs expose getters/setters or builder-created values.

### Request payloads

The following field lists describe the accepted request shapes. Fields not listed are not client-controlled.

| DTO | JSON fields and contract constraints |
|---|---|
| `LoginRequest` | `username` (3–50 characters; letters, digits, `.`, `_`, `-`), `password` (required; max 128 characters in request validation) |
| `UserCreateRequest` | `username` (same pattern as login), `password` (8–72 characters), `fullName` (max 100), `role` (`ADMIN` or `CASHIER`) |
| `UserUpdateRequest` | `fullName` (required; max 100), `role` (required) |
| `ResetPasswordRequest` | `newPassword` (8–72 characters) |
| `ChangePasswordRequest` | `currentPassword`, `newPassword` (8–72 characters) |
| `CategoryRequest` | `name` (required; max 100 characters) |
| `ProductCreateRequest` | `name` (required; max 150), `description` (max 500), `categoryId`, `costPrice` and `sellingPrice` (nonnegative; max 2 fraction digits), `initialStock` and `minimumStock` (nonnegative integers), `imageUrl` (max 500) |
| `ProductUpdateRequest` | `name` (required; max 150), `description` (max 500), `categoryId`, `costPrice` and `sellingPrice` (nonnegative; max 2 fraction digits), `minimumStock` (nonnegative integer), `imageUrl` (max 500) |
| `RestockRequest` | `quantity` (integer >= 1) |
| `BulkRestockRequest` | `items: [{ productId, quantity }]` (1–200 items; quantity 1–100000; product IDs must be distinct) |
| `StockAdjustmentRequest` | `quantityChange` (integer -100000..100000, but not zero), `note` (required; max 255) |
| `CustomerRequest` | `name` (required; max 150), `phone` (optional; 9–15 digits, optional leading `+`), `email` (optional; valid email, max 150), `address` (max 255) |
| `OpenShiftRequest` | `openingCash` (nonnegative; max 2 fraction digits; required when cash drawer is enabled) |
| `CloseShiftRequest` | `closingCash` (nonnegative; max 2 fraction digits; required when this shift tracks drawer cash) |
| `CreateSaleRequest` | optional `customerId`; `items: [{ productId, quantity, discount }]` (1–100 lines; quantity 1–100000; discount nonnegative and not greater than line gross); `payments: [{ method, amount, referenceNo }]` (1–5 methods; positive amount; methods distinct; `referenceNo` max 100) |
| `VoidSaleRequest` | `reason` (required; max 255 characters) |
| `CreateExchangeRequest` | `saleId`, `reason`; `returnedItems: [{ saleItemId, quantity }]` (1–100 lines); `newItems` (sale item shape, 1–100 lines); optional `customerId`; optional `payments` (payment shape, max 5) |
| `StoreSettingsRequest` | `storeName` (required; max 150), `address` (max 255), `phone` (optional; max 30; 9–15 digits with optional leading `+`), `cashDrawerEnabled` (required boolean), `receiptFooterText` (max 255) |

Amounts in product and sale requests allow up to 17 integer digits and 2 fraction digits where the DTO declares `@Digits`. Exchange returned-line quantities are 1–100000. The backend also checks business constraints beyond bean validation, including active categories/products/customers, stock availability, and payment reconciliation.

### Example: checkout

```json
{
  "customerId": null,
  "items": [
    {
      "productId": "2f27b7a2-7de4-4e50-ae3f-a832a3c2503b",
      "quantity": 2,
      "discount": 100.00
    }
  ],
  "payments": [
    {
      "method": "CASH",
      "amount": 2500.00,
      "referenceNo": null
    }
  ]
}
```

`discount` is an amount off the entire line, not a per-unit discount. Do not send product price or cost: the server loads both from the database. Payment methods are `CASH`, `CARD`, and `OTHER`. For cash, `amount` is the amount handed over; the response's `changeGiven` reports change, while the stored/returned cash payment amount is the amount retained. Each payment method may occur at most once, and payment totals must cover the amount due.

### Example: exchange

```json
{
  "saleId": "d63d5a4f-1dc7-45c3-b2d0-d4cb855c4cc3",
  "reason": "WRONG_ITEM",
  "returnedItems": [
    {
      "saleItemId": "830ec0cb-6647-4c50-8f04-6386f7431124",
      "quantity": 1
    }
  ],
  "newItems": [
    {
      "productId": "7cc9899b-0c28-49c5-9c0a-358cc48164b1",
      "quantity": 1,
      "discount": 0
    }
  ],
  "customerId": null,
  "payments": [
    {
      "method": "CASH",
      "amount": 500.00,
      "referenceNo": null
    }
  ]
}
```

`reason` is one of `DEFECTIVE`, `WRONG_ITEM`, `CUSTOMER_CHANGED_MIND`, or `OTHER`. `saleItemId` refers to a line in the original sale, not a product ID. Payment covers only the amount due after return credit and may be an empty list when no difference is owed.

### Response models

| Response type | JSON fields |
|---|---|
| `AuthUserResponse` | `id`, `username`, `fullName`, `role` |
| `UserResponse` | `id`, `username`, `fullName`, `role`, `status`, `createdAt`, `updatedAt` |
| `CategoryResponse` | `id`, `name`, `status` |
| `ProductResponse` | `id`, `sku`, `barcode`, `name`, `description`, `categoryId`, `categoryName`, `sellingPrice`, `stockQuantity`, `minimumStock`, `status`, `imageUrl`, `createdAt`, `updatedAt`, optional `costPrice` |
| `CustomerResponse` | `id`, `name`, `phone`, `email`, `address`, `status`, `createdAt`, `updatedAt` |
| `ShiftResponse` | `id`, `userId`, `username`, `userFullName`, `openingCash`, `closingCash`, `status`, `openedAt`, `closedAt`, optional `expectedCash`, optional `cashDifference` |
| `SaleResponse` | `id`, `invoiceNo`, `status`, `paymentStatus`, `customerId`, `customerName`, `cashierId`, `cashierName`, `shiftId`, `subtotal`, `discount`, `total`, `items`, `payments`, `changeGiven`, `createdAt`, optional `voidReason`, `voidedByName`, `voidedAt` |
| `SaleItemResponse` | `id`, `productId`, `productName`, `productSku`, `quantity`, `returnedQuantity`, `unitPrice`, `subtotal`, `discount`, `lineTotal` |
| `PaymentResponse` | `id`, `method`, `amount`, `status`, `referenceNo` |
| `SaleSummaryResponse` | `id`, `invoiceNo`, `status`, `customerName`, `cashierName`, `total`, `createdAt` |
| `ReceiptResponse` | `printType`, `printedAt`, `storeName`, `storeAddress`, `storePhone`, `footerText`, `sale` |
| `ReturnLookupResponse` | `saleId`, `invoiceNo`, `customerName`, `soldAt`, `returnDeadline`, `returnable`, `notReturnableReason`, `items` |
| `ReturnLookupItemResponse` | `saleItemId`, `productId`, `productName`, `productSku`, `quantity`, `returnedQuantity`, `returnableQuantity`, `lineTotal`, `paidPerUnit` |
| `ReturnResponse` | `id`, `saleId`, `originalInvoiceNo`, `reason`, `cashierName`, `items`, `restockedToStock`, `totalCredited`, `exchangeTotal`, `amountPaid`, `exchangeSale`, `createdAt` |
| `ReturnItemResponse` | `saleItemId`, `productName`, `productSku`, `quantityReturned`, `creditedAmount` |
| `StockMovementResponse` | `id`, `productId`, `productName`, `sku`, `changeQty`, `reason`, `saleId`, `returnId`, `note`, `createdByName`, `createdAt` |
| `SalesSummaryResponse` | `from`, `to`, `saleCount`, `subtotal`, `discount`, `grossSales`, `exchangeCount`, `returnsCredit`, `netSales`, `cashReceived`, `cardReceived`, `otherReceived` |
| `TopProductResponse` | `productId`, `productName`, `productSku`, `unitsSold`, `netRevenue` |
| `LowStockResponse` | `productId`, `sku`, `name`, `categoryName`, `stockQuantity`, `minimumStock`, `shortage` |
| `DailySalesResponse` | `date`, `saleCount`, `grossSales`, `returnsCredit`, `netSales` |
| `ProfitReportResponse` | `from`, `to`, `netSales`, `costOfGoods`, `profit`, `marginPercent` |
| `StoreSettingsResponse` | `storeName`, `address`, `phone`, `cashDrawerEnabled`, `receiptFooterText`, `updatedAt` |

For paged endpoints, Spring Data's `PagedModel<T>` response contains a `content` array and page metadata (`size`, `totalElements`, `totalPages`, `number`).

`ProductResponse.costPrice` and `ShiftResponse.expectedCash`/`cashDifference` are omitted when not visible to the caller. Sale void metadata is omitted when `null`; walk-in customer values may be `null`.

## Error responses

Application and security errors use JSON with a `status`, `message`, and `timestamp`. Validation errors also include an `errors` object keyed by field.

Example validation response:

```json
{
  "status": 400,
  "message": "Validation failed",
  "errors": {
    "name": "Name must not be blank"
  },
  "timestamp": "2026-12-25T12:30:00"
}
```

| Status | Meaning | Typical causes |
|---|---|---|
| `400 Bad Request` | Request cannot be parsed or validated | Malformed JSON, invalid UUID/date/enum, bean validation failure |
| `401 Unauthorized` | Authentication failed or is missing/expired | Invalid credentials, no session, expired concurrent session |
| `403 Forbidden` | Authenticated caller is denied | Missing/invalid CSRF token or insufficient role |
| `404 Not Found` | Resource does not exist or is outside caller-visible ownership | Unknown ID; cashier requesting another cashier's sale/shift |
| `409 Conflict` | Request conflicts with business/data rules | Insufficient stock, inactive resource, invalid shift state, duplicate or invalid exchange, reversed report date range |
| `429 Too Many Requests` | Login temporarily blocked | Five failed attempts within the lockout window |

Representative error body:

```json
{
  "status": 409,
  "message": "Not enough stock for: Example product",
  "timestamp": "2026-12-25T12:30:00"
}
```

The global handler does not define a uniform JSON body for every unexpected server error. Do not rely on a particular `500` payload.

## Runtime and communication model

This repository deploys one Spring Boot application exposing the API on port `8080`; the business feature packages are modules within that process, not separately addressable services. API calls are synchronous HTTP/JSON. Controllers call services directly, and services use repositories to access PostgreSQL. There is no API gateway, broker, GraphQL endpoint, gRPC contract, service discovery, retry policy, or circuit breaker configured in the application.

No management/observability endpoints or custom metrics are exposed by the source configuration. CORS, session security, and role checks are part of the API contract; production TLS is expected to terminate at the reverse proxy.

| Deployable service | Port | Category | Purpose |
|---|---:|---|---|
| POS Backend (`com.pos:backend`) | `8080` | API and business logic | Retail POS REST API and its in-process business modules |

| Service | Web | Persistence | Discovery | Gateway | Management / metrics |
|---|---|---|---|---|---|
| POS Backend | Spring MVC | Spring Data JPA / PostgreSQL | None | None | No Actuator endpoints or custom metrics configured |

<!-- mermaid-checked: every participant uses `participant Id as "Label"`, no \n in aliases/messages/notes, every alt/opt/loop closed by end, no `:` inside any alias -->
```mermaid
sequenceDiagram
    participant Client as "POS Client"
    participant Security as "Spring Security"
    participant Controller as "Sale Controller"
    participant Service as "Sale Service"
    participant Repository as "Repositories"
    participant Database as "PostgreSQL"

    Client->>Security: POST /api/sales with session and CSRF token
    Security->>Controller: Authenticated request
    Controller->>Service: createSale(userId, CreateSaleRequest)
    Service->>Repository: Load shift, products, customer, and invoice counter
    Repository->>Database: Read and allocate invoice number
    Database-->>Repository: Sale inputs and invoice number
    Service->>Repository: Save sale, reserve stock, movement rows, and payments
    Repository->>Database: Execute transactional writes
    alt Checkout succeeds
        Database-->>Repository: Commit
        Repository-->>Service: Persisted sale
        Service-->>Controller: SaleResponse
        Controller-->>Client: 201 Created with Location
    else Validation or stock rule fails
        Database-->>Repository: Roll back transaction
        Service-->>Controller: Business-rule error
        Controller-->>Client: 409 Conflict
    end
```

## Known contract and implementation caveats

1. **User-management authorization:** `/api/users/**` currently requires authentication but not the `ADMIN` role. This contradicts the apparent intended policy and exposes privilege-changing operations to cashiers. Restrict these endpoints before treating the documented role model as secure.
2. **Sale-void stock movement schema:** the Java `StockMovementReason` enum and void service use `VOID`, but the checked-in baseline migration's `chk_stock_movements_reason` constraint permits only `INITIAL`, `RESTOCK`, `SALE`, `RETURN`, and `ADJUSTMENT`. With a database created from that migration, the stock movement insert during a void violates the constraint and the transaction rolls back. Add a forward Flyway migration or change the service/schema consistently before relying on sale void.
3. **No generated API specification:** there is no OpenAPI document or Swagger UI. This Markdown and the controller/DTO source are the available API contract.

## Source of truth and change checklist

The endpoint mappings live in feature `*Controller` classes; request/response shapes live in each feature's `dto` package; authentication and URL-level access are configured in `SecurityConfig`; global application errors are defined in `GlobalExceptionHandler`. When changing an endpoint, update this document with its method/path, authentication and role requirement, parameters/body, successful status and response shape, and relevant error or ownership behavior.
