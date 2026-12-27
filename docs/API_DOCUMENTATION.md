# API Documentation - SOA Sales Management System

**Version:** 1.0.0  
**Last Updated:** 2024-12-27

---

## Table of Contents

- [Authentication](#authentication)
- [Auth Service (Port 9001)](#auth-service-port-9001)
- [Product Service (Port 9002)](#product-service-port-9002)
- [Order Service (Port 9003)](#order-service-port-9003)
- [Reporting Service (Port 9004)](#reporting-service-port-9004)
- [Error Codes](#error-codes)

---

## Authentication

Protected API endpoints require JWT authentication. Auth login/verification/logout,
service health checks, assets, and CORS preflight requests are exempt.

### How to Authenticate

1. **Login** to get JWT token:
```http
POST http://localhost:9001/api/auth/login
Content-Type: application/json

{
  "userName": "admin",
  "password": "123456"
}
```

2. **Use token** in subsequent requests:
```http
GET http://localhost:9002/api/products
Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...
```

3. **Token expires** after 1 hour (configurable)

---

## Auth Service (Port 9001)

Base URL: `http://localhost:9001`

### POST /api/auth/login

Authenticate user and receive JWT token.

**Request:**
```json
{
  "userName": "admin",
  "password": "123456"
}
```

**Response (Success - 200):**
```json
{
  "success": true,
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "userName": "admin",
  "expiresIn": 3600
}
```

**Response (Failed - 401):**
```json
{
  "message": "Invalid username or password"
}
```

---

### POST /api/auth/verify

Verify JWT token validity.

**Request Headers:**
```
Authorization: Bearer <token>
```

**Response (Valid - 200):**
```json
{
  "success": true,
  "valid": true,
  "userName": "admin",
  "message": "Token hợp lệ"
}
```

**Response (Invalid - 401):**
```json
{
  "success": false,
  "message": "Token không hợp lệ hoặc đã hết hạn"
}
```

---

### GET /health

Check service health.

**Response (200):**
```json
{
  "status": "UP",
  "service": "Auth Service",
  "port": 9001
}
```

---

## Product Service (Port 9002)

Base URL: `http://localhost:9002`

**Authentication:** Required for all endpoints

---

### GET /api/products

Get all products. Add the optional `search` query parameter to match product
names or descriptions (for example, `/api/products?search=laptop`).

**Response (200):**
```json
[
  {
    "id": 1,
    "name": "Laptop Dell XPS 13",
    "price": 25000000,
    "cost": 20000000,
    "stock": 50,
    "description": "Laptop cao cấp",
    "createdAt": "2024-12-27T10:00:00",
    "updatedAt": "2024-12-27T10:00:00"
  },
  {
    "id": 2,
    "name": "iPhone 15 Pro",
    "price": 30000000,
    "cost": 25000000,
    "stock": 100,
    "description": "Smartphone mới nhất",
    "createdAt": "2024-12-27T10:00:00",
    "updatedAt": "2024-12-27T10:00:00"
  }
]
```

---

### GET /api/products/:id

Get product by ID.

**Path Parameters:**
- `id` (integer) - Product ID

**Response (200):**
```json
{
  "id": 1,
  "name": "Laptop Dell XPS 13",
  "price": 25000000,
  "cost": 20000000,
  "stock": 50,
  "description": "Laptop cao cấp",
  "createdAt": "2024-12-27T10:00:00",
  "updatedAt": "2024-12-27T10:00:00"
}
```

**Response (404):**
```json
{
  "error": "Product not found"
}
```

---

### POST /api/products

Create new product.

**Request Body:**
```json
{
  "name": "MacBook Pro M3",
  "price": 45000000,
  "cost": 38000000,
  "stock": 20,
  "description": "Laptop Apple mới nhất"
}
```

**Response (201):**
```json
{
  "id": 3,
  "name": "MacBook Pro M3",
  "price": 45000000,
  "cost": 38000000,
  "stock": 20,
  "description": "Laptop Apple mới nhất",
  "createdAt": "2024-12-27T15:30:00",
  "updatedAt": "2024-12-27T15:30:00"
}
```

---

### PUT /api/products/:id

Update existing product.

**Path Parameters:**
- `id` (integer) - Product ID

**Request Body:**
```json
{
  "name": "Laptop Dell XPS 13 (Updated)",
  "price": 24000000,
  "cost": 19500000,
  "stock": 45,
  "description": "Laptop cao cấp - Giảm giá"
}
```

**Response (200):**
```json
{
  "id": 1,
  "name": "Laptop Dell XPS 13 (Updated)",
  "price": 24000000,
  "cost": 19500000,
  "stock": 45,
  "description": "Laptop cao cấp - Giảm giá",
  "createdAt": "2024-12-27T10:00:00",
  "updatedAt": "2024-12-27T16:00:00"
}
```

---

### DELETE /api/products/:id

Delete product.

**Path Parameters:**
- `id` (integer) - Product ID

**Response (200):**
```json
{
  "message": "Product deleted successfully"
}
```

**Response (404):**
```json
{
  "error": "Product not found"
}
```

---

### POST /api/products/:id/increase-stock

Increase product stock (nhập kho).

**Path Parameters:**
- `id` (integer) - Product ID

**Request Body:**
```json
{
  "quantity": 50
}
```

**Response (200):**
```json
{
  "id": 1,
  "name": "Laptop Dell XPS 13",
  "stock": 100,
  "message": "Stock increased successfully"
}
```

---

### POST /api/products/:id/decrease-stock

Decrease product stock (xuất kho).

**Path Parameters:**
- `id` (integer) - Product ID

**Request Body:**
```json
{
  "quantity": 10
}
```

**Response (200):**
```json
{
  "id": 1,
  "name": "Laptop Dell XPS 13",
  "stock": 90,
  "message": "Stock decreased successfully"
}
```

**Response (400 - Insufficient stock):**
```json
{
  "error": "Insufficient stock",
  "available": 5,
  "requested": 10
}
```

---

### GET /health

Check service health.

**Response (200):**
```json
{
  "status": "UP",
  "service": "Product Service",
  "port": 9002
}
```

---

## Order Service (Port 9003)

Base URL: `http://localhost:9003`

**Authentication:** Required for all endpoints

---

### GET /api/orders

Get orders, optionally filtered by `status` and searched by customer name,
phone, email, or order ID.

**Example:** `GET /api/orders?search=nguyen&status=CONFIRMED`

**Response (200):**
```json
[
  {
    "id": 1,
    "productId": 1,
    "productName": "Laptop Dell XPS 13",
    "quantity": 2,
    "totalPrice": 50000000,
    "customerName": "Nguyen Van A",
    "customerPhone": "0901234567",
    "status": "PENDING",
    "createdAt": "2024-12-27T14:00:00",
    "updatedAt": "2024-12-27T14:00:00"
  }
]
```

---

### GET /api/orders/:id

Get order by ID.

**Path Parameters:**
- `id` (long) - Order ID

**Response (200):**
```json
{
  "id": 1,
  "productId": 1,
  "productName": "Laptop Dell XPS 13",
  "quantity": 2,
  "totalPrice": 50000000,
  "customerName": "Nguyen Van A",
  "customerPhone": "0901234567",
  "status": "PENDING",
  "createdAt": "2024-12-27T14:00:00",
  "updatedAt": "2024-12-27T14:00:00"
}
```

---

### POST /api/orders

Create new order.

**Business Logic:**
1. Check product stock availability
2. If sufficient → Decrease stock
3. Create order with PENDING status

**Request Body:**
```json
{
  "productId": 1,
  "quantity": 2,
  "customerName": "Nguyen Van B",
  "customerPhone": "0912345678"
}
```

**Response (201 - Success):**
```json
{
  "id": 2,
  "productId": 1,
  "quantity": 2,
  "totalPrice": 50000000,
  "customerName": "Nguyen Van B",
  "customerPhone": "0912345678",
  "status": "PENDING",
  "createdAt": "2024-12-27T16:00:00"
}
```

**Response (400 - Insufficient stock):**
```json
{
  "error": "Insufficient stock",
  "available": 5,
  "requested": 10
}
```

**Response (404 - Product not found):**
```json
{
  "error": "Product not found"
}
```

---

### PATCH /api/orders/:id/status

Update order status.

**Path Parameters:**
- `id` (long) - Order ID

**Request Body:**
```json
{
  "status": "COMPLETED"
}
```

**Valid Status Values:**
- `PENDING` - Đang chờ xử lý
- `PROCESSING` - Đang xử lý
- `COMPLETED` - Hoàn thành
- `CANCELLED` - Đã hủy

**Response (200):**
```json
{
  "id": 1,
  "status": "COMPLETED",
  "message": "Order status updated"
}
```

**Business Logic for CANCELLED:**
- Automatically restores product stock

---

### DELETE /api/orders/:id

Delete order.

**Path Parameters:**
- `id` (long) - Order ID

**Business Logic:**
- If status = PENDING or PROCESSING → Restore stock
- Delete order record

**Response (200):**
```json
{
  "message": "Order deleted successfully",
  "stockRestored": true
}
```

---

### GET /health

Check service health.

**Response (200):**
```json
{
  "status": "UP",
  "service": "Order Service",
  "port": 9003
}
```

---

## Reporting Service (Port 9004)

Base URL: `http://localhost:9004`

**Authentication:** Required for all endpoints

Reporting Service reads only its own `ReportingDB`. Order and Product Services
write versioned domain events to transactional outboxes and publish them to
RabbitMQ. Reporting consumes those events, applies each `EventID` once, and
updates its local report projections. Reports are eventually consistent and may
lag behind a successful product or order change by a few seconds.
For legacy sales with no recorded cost snapshot, order `cost`/`profit` and the
affected product `totalCost`/`profit` are returned as JSON `null` and shown as
"Chưa xác định" in the UI. Cancelled orders are excluded from realized cost.

---

### GET /api/reports/dashboard

Get dashboard summary report.

**Response (200):**
```json
{
  "totalProducts": 5,
  "totalOrders": 8,
  "completedOrders": 2,
  "pendingOrders": 2,
  "totalRevenue": 35350000,
  "totalItemsSold": 15,
  "totalStockQuantity": 125,
  "averageOrderValue": 4985714
}
```

---

### GET /api/reports/products

Get product performance report.

**Response (200):**
```json
[
  {
    "productId": 1,
    "productName": "Laptop Dell XPS 13",
    "stockQuantity": 20,
    "unitsSold": 1,
    "totalRevenue": 15000000,
    "totalCost": 12000000,
    "profit": 3000000
  },
  {
    "productId": 2,
    "productName": "iPhone 15 Pro",
    "stockQuantity": 50,
    "unitsSold": 4,
    "totalRevenue": 1400000,
    "totalCost": 880000,
    "profit": 520000
  }
]
```

---

### GET /api/reports/revenue

Returns the per-product revenue data in the same shape as `/api/reports/products`.

---

### GET /api/reports/profit

Returns per-product revenue, cost, and profit, ordered by profit.

---

### GET /api/reports/inventory

Returns per-product stock quantity and units sold.

---

### GET /api/reports/orders

Get order-level revenue, cost, and profit report.

**Response (200):**
```json
[
  {
    "orderId": 1,
    "customerName": "Nguyễn Văn An",
    "totalItems": 3,
    "revenue": 15700000,
    "cost": 12440000,
    "profit": 3260000,
    "orderStatus": "PENDING",
    "orderedAt": "2026-12-22T12:00:00"
  }
]
```

---

### GET /health

Check service health.

**Response (200):**
```json
{
  "status": "UP",
  "service": "Reporting Service",
  "port": 9004
}
```

---

## Error Codes

### HTTP Status Codes

| Code | Meaning | Description |
|------|---------|-------------|
| 200 | OK | Request successful |
| 201 | Created | Resource created successfully |
| 400 | Bad Request | Invalid request data |
| 401 | Unauthorized | Missing or invalid JWT token |
| 404 | Not Found | Resource not found |
| 500 | Internal Server Error | Server error |

### Common Error Response Format

```json
{
  "error": "Error message description",
  "timestamp": "2024-12-27T17:00:00",
  "path": "/api/products/999"
}
```

---

## Rate Limiting

Currently not implemented. Consider adding in production:
- 100 requests per minute per IP
- 1000 requests per hour per authenticated user

---

## Pagination

Currently all list endpoints return full results.

**Future Enhancement:**
```
GET /api/products?page=1&limit=20
```

---

## Testing with cURL

### Login and get token:
```bash
curl -X POST http://localhost:9001/login \
  -H "Content-Type: application/json" \
  -d '{"userName":"admin","password":"123456"}'
```

### Use token to get products:
```bash
TOKEN="eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."

curl http://localhost:9002/api/products \
  -H "Authorization: Bearer $TOKEN"
```

### Create order:
```bash
curl -X POST http://localhost:9003/api/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "productId": 1,
    "quantity": 2,
    "customerName": "Test User",
    "customerPhone": "0901234567"
  }'
```

