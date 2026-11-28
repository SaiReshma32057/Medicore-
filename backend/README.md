# Medicore Backend

This directory contains 11 independently deployable Spring Boot 3.2 services targeting Java 17. Eureka runs first, the Gateway runs on 8080, and domain services register with Eureka on ports 8081-8089.

## Services

| Service | Port | Responsibility |
|---|---:|---|
| eureka-server | 8761 | Service registry |
| api-gateway | 8080 | Eureka-backed routing |
| user-service | 8081 | Registration, login, JWT |
| medicine-service | 8082 | Medicine catalog |
| inventory-service | 8083 | Locked stock mutations |
| order-service | 8084 | Orders and inventory reservation via Feign |
| prescription-service | 8085 | Prescription lifecycle |
| payment-service | 8086 | Payment lifecycle |
| fulfillment-service | 8087 | Fulfillment lifecycle |
| delivery-service | 8088 | Delivery tracking |
| notification-service | 8089 | Notification dispatch state |

## Configuration

For local development, all nine database-backed services use MySQL username `root` and password `root`, configured directly in their `application.properties` files. The user service and API gateway still require the same `JWT_SECRET` environment variable to sign and validate tokens; use a high-entropy secret of at least 32 bytes. Optional variables include `MYSQL_HOST` (default `localhost`), `MYSQL_PORT` (default `3306`), `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE`, and `JWT_EXPIRATION_MS` (default `3600000`). Every service uses database `medicoree_db` and the exact JDBC URL configured in its properties. Do not use the local database credentials in production.

The payment service supports UPI through Razorpay and cash on delivery. Set `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` in the payment-service environment to enable UPI test checkout; never commit these values. The test/live mode is determined by the Razorpay keys.

## Run and test

From each service directory run `mvn -q compile` and `mvn -q test`. Start Eureka before the other services, then start the Gateway and domain services independently with `mvn spring-boot:run`.

## API examples

Register with `POST /api/auth/register` using `{ "email":"user@example.com", "password":"password123", "name":"User" }`, then login at `/api/auth/login` and send `Authorization: Bearer <token>` to protected endpoints. Create medicines at `POST /api/medicines`; reserve stock at `POST /api/inventory/{medicineId}/reserve`; create orders at `POST /api/orders`.

### Payments

Create a UPI payment with `POST /api/payments` and `{ "orderId": 123, "amount": 299.00, "method": "UPI", "currency": "INR" }`. The response contains the Razorpay order reference and public key ID for checkout. After checkout, verify it with `POST /api/payments/{id}/verify` and `{ "razorpay_order_id": "...", "razorpay_payment_id": "...", "razorpay_signature": "..." }`. The service verifies the signature and amount, captures authorized payments, and records the transaction ID. For cash on delivery, set `"method": "CASH_ON_DELIVERY"`; use `PATCH /api/payments/{id}/status?value=AUTHORIZED` and then `value=CAPTURED` to record fulfillment progress. UPI refunds use `POST /api/payments/{id}/refund` with optional `{ "amount": 100.00 }` (omit the body for a full refund); check asynchronous progress with `POST /api/payments/{id}/refund/refresh`.

Insufficient inventory returns HTTP 409 and does not reduce available stock. Cross-service references are scalar IDs; no service shares JPA entities.
