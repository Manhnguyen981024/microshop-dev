# Order-Service: luồng xử lý chi tiết

Tài liệu mô tả order-service làm gì với dữ liệu ở từng bước: **ghi vào bảng nào, đơn ở trạng thái nào, khi nào đổi trạng thái, phát message gì và service nào xử lý message đó**.

> **Hai mức triển khai.** Tài liệu ghi rõ từng phần thuộc mức nào:
>
> | Ký hiệu | Ý nghĩa |
> |---|---|
> | ✅ **Đã có** | Đã chạy trong `microshop-dev/order-service`: giỏ hàng, đặt hàng, xem đơn, thanh toán bất đồng bộ qua Kafka (phía order-service), xác thực JWT |
> | 🔜 **Sẽ làm** | Có ở project gốc (`microshop/`), chưa làm ở bản dev: payment-service (trừ ví, trả kết quả thanh toán) và notification-service |

---

## 1. Tổng quan

```mermaid
flowchart LR
    C[Client / Gateway] -->|REST, Bearer JWT| O[order-service :8082]
    O -->|REST GET /internal/products| P[product-service :8081]
    O --- ODB[(order_db<br/>cart_item, orders, order_item)]
    P --- PDB[(product_db<br/>product)]
    O -- "order-events" --> K{{Kafka}}
    K -. "🔜 order-events" .-> PAY[payment-service]
    K -. "🔜 order-events" .-> N[notification-service]
    PAY -. "🔜 payment-events" .-> K
    K -- "payment-events" --> O
```

- order-service **chỉ sở hữu** `order_db`. Tên và giá sản phẩm lấy từ product-service qua REST. Hai service không JOIN database của nhau.
- User hiện tại:
  - ✅ lấy từ JWT do auth-service ký: `userId` = claim `sub`, `username` = claim `preferred_username` (`@AuthenticationPrincipal Jwt`).
  - `SecurityConfig`: `/api/cart/**`, `/api/orders/**` cần `ROLE_USER`; `/api/admin/**` cần `ROLE_ADMIN`.

---

## 2. Entity và bảng

Schema do Flyway tạo: `order-service/src/main/resources/db/migration/V1__create_cart_and_order.sql`.

```mermaid
erDiagram
    cart_item {
        UUID id PK
        VARCHAR user_id "UNIQUE(user_id, product_id)"
        UUID product_id "khong co FK: product o DB khac"
        INT quantity "CHECK > 0"
        TIMESTAMPTZ added_at
    }
    orders ||--|{ order_item : "1 don - nhieu dong"
    orders {
        UUID id PK
        VARCHAR user_id
        VARCHAR username
        VARCHAR status "PENDING_PAYMENT, PAYMENT_PROCESSING, PAID, PAYMENT_FAILED"
        NUMERIC total_amount
        VARCHAR failure_reason
        BIGINT version "optimistic lock"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    order_item {
        UUID id PK
        UUID order_id FK "ON DELETE CASCADE"
        UUID product_id
        VARCHAR product_name "snapshot luc dat"
        NUMERIC unit_price "snapshot luc dat"
        INT quantity
    }
```

| Entity (Java) | Bảng | Vai trò | Điểm chú ý |
|---|---|---|---|
| `CartItem` | `cart_item` | 1 dòng giỏ hàng của 1 user | Chỉ lưu `product_id` và `quantity`. **Không lưu tên và giá**: lần nào xem giỏ cũng hỏi product-service để lấy giá mới nhất. Mỗi cặp (user, sản phẩm) chỉ có 1 dòng |
| `Order` | `orders` | Đơn hàng | Có `status` (state machine, mục 4) và `@Version` (optimistic lock: 2 request cùng sửa 1 đơn thì 1 request bị lỗi, thay vì âm thầm ghi đè nhau) |
| `OrderItem` | `order_item` | Dòng hàng trong đơn | **Chụp lại** tên và giá lúc đặt. Product đổi giá hoặc ngừng bán sau đó thì đơn cũ không bị ảnh hưởng. Chỉ `Order.addItem()` mới tạo được `OrderItem` |
| `OrderStatus` | (cột `orders.status`) | Enum trạng thái | `canMoveTo()` quyết định chuyển trạng thái nào là hợp lệ |

`cart_item.product_id` và `order_item.product_id` **không có foreign key** tới bảng `product`, vì bảng đó nằm trong database của service khác.

---

## 3. Luồng chi tiết theo API

Mỗi bước dưới đây ghi rõ: gọi service nào, chạy câu SQL nào trên `order_db`, phát event gì.

### 3.1. Thêm vào giỏ: `POST /api/cart/items` ✅

Body: `{ "productId": "...", "quantity": 2 }`. Code: `CartServiceImpl.add()`.

| # | Hành động | Ở đâu |
|---|---|---|
| 1 | Validate `quantity` trong khoảng 1..99, không đạt thì trả **400** | Controller (`@Valid`) |
| 2 | `GET /internal/products?ids={productId}` để kiểm tra sản phẩm có tồn tại và `active = true`. Không đạt thì trả **422**. product-service chết hoặc trả lời chậm quá 3 giây thì trả **503** | product-service (REST) |
| 3 | `SELECT * FROM cart_item WHERE user_id = ? AND product_id = ?` | `order_db` |
| 4a | Đã có trong giỏ: `UPDATE cart_item SET quantity = quantity + ? WHERE id = ?` (cộng dồn) | `order_db` |
| 4b | Chưa có: **`INSERT INTO cart_item`** `(id, user_id, product_id, quantity, added_at)` | `order_db` |
| 5 | Trả về toàn bộ giỏ: gọi product-service thêm 1 lần để ghép tên và giá | |

**Không phát event nào.** Giỏ hàng là dữ liệu riêng của order-service.

Các API giỏ hàng khác:

| API | SQL trên `cart_item` |
|---|---|
| `GET /api/cart` | `SELECT ... WHERE user_id = ? ORDER BY added_at`, sau đó gọi product-service để lấy tên và giá. Sản phẩm ngừng bán vẫn hiện trong giỏ, nhưng có `available = false` và không được tính vào tổng |
| `PUT /api/cart/items/{productId}` | `UPDATE cart_item SET quantity = ?`. Sản phẩm không có trong giỏ thì trả **404** |
| `DELETE /api/cart/items/{productId}` | `DELETE ... WHERE user_id = ? AND product_id = ?` |
| `DELETE /api/cart` | `DELETE ... WHERE user_id = ?` |

### 3.2. Đặt hàng: `POST /api/orders` ✅

Code: `OrderServiceImpl.checkout()`. Toàn bộ bước 1 đến 5 chạy trong **1 transaction**: lỗi ở bất kỳ bước nào thì rollback hết, giỏ hàng vẫn còn nguyên.

| # | Hành động | Bảng |
|---|---|---|
| 1 | `SELECT * FROM cart_item WHERE user_id = ?`. Giỏ trống thì trả **422** "Gio hang dang trong" | `cart_item` |
| 2 | `GET /internal/products?ids=a,b,c`: lấy **giá mới nhất** của mọi sản phẩm trong 1 request. Có sản phẩm ngừng bán hoặc không tồn tại thì trả **422** | product-service |
| 3 | Tạo `Order` với `status = PENDING_PAYMENT`. Với mỗi dòng giỏ, gọi `addItem()` để chụp tên và giá, rồi cộng `total_amount += unit_price × quantity` | (trong bộ nhớ) |
| 4 | **`INSERT INTO orders`** (1 dòng), rồi **`INSERT INTO order_item`** (mỗi sản phẩm 1 dòng, nhờ `cascade = ALL`) | `orders`, `order_item` |
| 5 | **`DELETE FROM cart_item WHERE user_id = ?`**: xóa giỏ | `cart_item` |
| 6 | Commit, trả **201 Created** + header `Location: /api/orders/{id}`. Tăng counter `microshop.orders.placed` | |
| 7 | ✅ Sau khi commit, publish **`OrderPlaced`** lên topic `order-events` | Kafka |

Ví dụ dữ liệu sau khi đặt 2 bàn phím và 3 chuột:

```
orders:      id=4d04..  user_id=user-1  status=PENDING_PAYMENT  total_amount=3930000  version=0
order_item:  order_id=4d04..  product_name="Bàn phím cơ 87 phím"  unit_price=1290000  quantity=2
order_item:  order_id=4d04..  product_name="Chuột không dây"      unit_price=450000   quantity=3
cart_item:   (đã xóa hết dòng của user-1)
```

### 3.3. Xem đơn ✅

| API | SQL | Ghi chú |
|---|---|---|
| `GET /api/orders` | `SELECT ... FROM orders WHERE user_id = ? ORDER BY created_at DESC LIMIT 50` (có index `idx_orders_user`) | `order_item` được load kèm (`FetchType.EAGER`) |
| `GET /api/orders/{id}` | `SELECT ... WHERE id = ? AND user_id = ?` | Đơn của người khác trả **404** để không lộ là đơn đó tồn tại |
| `GET /api/admin/orders` | `SELECT ... ORDER BY created_at DESC LIMIT 100` | ✅ chỉ role ADMIN |

### 3.4. Thanh toán: `POST /api/orders/{id}/payment`

Code: `OrderServiceImpl.requestPayment()`, kết quả xử lý ở `PaymentEventListener` → `markPaid()` / `markPaymentFailed()`.

| # | Hành động | Bảng / Topic | Trạng thái |
|---|---|---|---|
| 1 | `SELECT ... WHERE id = ? AND user_id = ?`. Không thấy thì **404**. Đơn đang không cho phép thanh toán (ví dụ đã `PAID`) thì **409** (`ConflictException`) | `orders` | ✅ |
| 2 | **`UPDATE orders SET status = 'PAYMENT_PROCESSING', version = version + 1 WHERE id = ? AND version = ?`** | `orders` | ✅ |
| 3 | Commit, trả **202 Accepted** kèm đơn (`PAYMENT_PROCESSING`). Kết quả chưa có ngay, nên client phải polling `GET /api/orders/{id}` | | ✅ |
| 4 | Sau khi commit, publish **`PaymentRequested`** | `order-events` | ✅ |
| 5 | payment-service trừ ví, rồi publish **`PaymentSucceeded`** hoặc **`PaymentFailed`** | `payment-events` | 🔜 chưa có payment-service |
| 6 | order-service nhận kết quả: **`UPDATE orders SET status = 'PAID'`**, hoặc **`'PAYMENT_FAILED', failure_reason = ?`** | `orders` | ✅ |
| 7 | Sau khi commit, publish **`OrderPaid`** hoặc **`OrderPaymentFailed`** | `order-events` | ✅ |
| 8 | notification-service lưu thông báo cho user | `notification` (notification_db) | 🔜 |

---

## 4. Trạng thái đơn hàng

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: POST /api/orders (checkout)
    PENDING_PAYMENT --> PAYMENT_PROCESSING: POST /api/orders/{id}/payment
    PAYMENT_PROCESSING --> PAID: nhận PaymentSucceeded
    PAYMENT_PROCESSING --> PAYMENT_FAILED: nhận PaymentFailed
    PAYMENT_FAILED --> PAYMENT_PROCESSING: thanh toán lại (sau khi nạp tiền)
    PAID --> [*]
```

| Trạng thái | Ý nghĩa | Vào trạng thái này khi nào | Ai cập nhật |
|---|---|---|---|
| `PENDING_PAYMENT` | Đã đặt, chờ thanh toán | `POST /api/orders` thành công (lúc INSERT) | ✅ `OrderServiceImpl.checkout()` |
| `PAYMENT_PROCESSING` | Đã gửi yêu cầu sang payment-service, đang chờ kết quả | `POST /api/orders/{id}/payment` | ✅ `OrderServiceImpl.requestPayment()` |
| `PAID` | Đã trừ tiền thành công. **Trạng thái cuối**, không đổi được nữa | Nhận event `PaymentSucceeded` | ✅ `PaymentEventListener` gọi `markPaid()` |
| `PAYMENT_FAILED` | Trừ tiền thất bại (ví dụ ví không đủ tiền). Lý do lưu ở `failure_reason` | Nhận event `PaymentFailed` | ✅ `PaymentEventListener` gọi `markPaymentFailed()` |

**Quy tắc chuyển trạng thái** nằm ở `OrderStatus.canMoveTo()`, và `Order.moveTo()` kiểm tra quy tắc này trước khi đổi:

| Từ | Được chuyển sang |
|---|---|
| `PENDING_PAYMENT` | `PAYMENT_PROCESSING` |
| `PAYMENT_FAILED` | `PAYMENT_PROCESSING` (thanh toán lại) |
| `PAYMENT_PROCESSING` | `PAID`, `PAYMENT_FAILED` |
| `PAID` | (không chuyển được) |

Chuyển trạng thái không hợp lệ thì `moveTo()` trả `false`:
- Nếu do **user gọi API** thì trả 409.
- Nếu do **event Kafka đến trễ hoặc bị gửi trùng** (ví dụ nhận `PaymentFailed` khi đơn đã `PAID`) thì chỉ ghi log warn rồi bỏ qua, không ném lỗi. Nhờ vậy consumer an toàn khi Kafka giao lại message (at-least-once).

Mỗi lần đổi trạng thái, `updated_at` được cập nhật và `version` tăng 1 (optimistic lock).

---

## 5. Message (event)

Phía order-service đã có đủ (✅). payment-service và notification-service chưa có ở bản dev (🔜).

### 5.1. Topic

| Topic | Producer (chủ sở hữu) | Consumer group | Key | Partition |
|---|---|---|---|---|
| `order-events` | order-service | `payment-service`, `notification-service` | `orderId` | 3 |
| `payment-events` | payment-service | `order-service` | `orderId` | |
| `<topic>-dlt` | Spring Kafka | người vận hành xem tay | | |

- **Key = `orderId`**: mọi event của 1 đơn rơi vào cùng partition, nên được xử lý **đúng thứ tự**.
- **Pub/sub**: payment-service và notification-service là 2 consumer group khác nhau, nên **mỗi group nhận đủ 1 bản** của mọi event trong `order-events`. order-service không cần biết ai đang nghe.
- Consumer lỗi thì retry 3 lần, mỗi lần cách 1 giây, sau đó message bị đẩy sang `<topic>-dlt`. JSON hỏng thì không retry.

### 5.2. Event do order-service phát (topic `order-events`)

JSON có field `type` để consumer biết loại event:

| Event (`type`) | Phát khi nào | Field | Consumer xử lý |
|---|---|---|---|
| `OrderPlaced` | Đặt hàng thành công (sau khi commit INSERT `orders`) | `eventId, orderId, userId, username, totalAmount, itemCount, occurredAt` | **notification-service**: INSERT `notification` "Đặt hàng thành công". payment-service bỏ qua |
| `PaymentRequested` | User bấm thanh toán (sau khi commit UPDATE sang `PAYMENT_PROCESSING`) | `eventId, orderId, userId, amount, occurredAt` | **payment-service**: trừ ví. notification-service bỏ qua (đây là event nội bộ giữa order và payment) |
| `OrderPaid` | Sau khi cập nhật đơn sang `PAID` | `eventId, orderId, userId, username, amount, occurredAt` | **notification-service**: "Thanh toán thành công". payment-service bỏ qua |
| `OrderPaymentFailed` | Sau khi cập nhật đơn sang `PAYMENT_FAILED` | `eventId, orderId, userId, username, reason, occurredAt` | **notification-service**: "Thanh toán thất bại". payment-service bỏ qua |

Ví dụ:
```json
{"type":"PaymentRequested","eventId":"9b1c...","orderId":"4d04...","userId":"user-1","amount":3930000,"occurredAt":"2026-12-07T04:30:00Z"}
```

### 5.3. Event order-service nhận (topic `payment-events`)

| Event (`type`) | Do ai phát | Field | order-service xử lý (`PaymentEventListener`) |
|---|---|---|---|
| `PaymentSucceeded` | payment-service, sau khi trừ ví thành công | `eventId, orderId, userId, amount, balanceAfter, occurredAt` | `markPaid()`: UPDATE `status = PAID`, rồi publish `OrderPaid` |
| `PaymentFailed` | payment-service, khi ví không đủ tiền | `eventId, orderId, userId, reason, occurredAt` | `markPaymentFailed()`: UPDATE `status = PAYMENT_FAILED`, `failure_reason`, rồi publish `OrderPaymentFailed` |

### 5.4. Consumer làm gì với dữ liệu của chính nó

**payment-service** (`OrderEventListener` gọi `WalletService.pay()`, chỉ xử lý `PaymentRequested`):

| # | Hành động trên `payment_db` |
|---|---|
| 1 | Idempotency: `SELECT wallet_transaction WHERE event_id = ?`. Nếu đã xử lý rồi thì **gửi lại kết quả cũ**, không trừ tiền lần nữa |
| 2 | Đơn đã trả tiền thành công trước đó (user bấm thanh toán 2 lần) thì bỏ qua |
| 3 | User chưa có ví thì `INSERT wallet` với số dư mặc định 20.000.000 |
| 4 | `SELECT ... FROM wallet WHERE user_id = ? FOR UPDATE`: khóa dòng ví để 2 thanh toán song song không cùng trừ |
| 5a | Đủ tiền: `UPDATE wallet SET balance = balance - ?` + `INSERT wallet_transaction (PAYMENT, SUCCESS, event_id)`, rồi publish `PaymentSucceeded` |
| 5b | Không đủ: `INSERT wallet_transaction (PAYMENT, FAILED, reason)`, rồi publish `PaymentFailed` |

Ở mức DB có 2 lớp bảo vệ chống trừ tiền 2 lần:
- `wallet_transaction.event_id` có ràng buộc **UNIQUE**.
- Unique index `(order_id) WHERE type='PAYMENT' AND status='SUCCESS'`: mỗi đơn chỉ được trừ tiền thành công 1 lần.

**notification-service** (`OrderEventListener`):

| Event | Hành động trên `notification_db` |
|---|---|
| `OrderPlaced`, `OrderPaid`, `OrderPaymentFailed` | `INSERT notification` (type `ORDER_PLACED`, `ORDER_PAID`, `PAYMENT_FAILED`) và ghi log. Thực tế có thể gửi email hoặc push |
| `PaymentRequested` | Bỏ qua |
| Event bị giao trùng | `notification.event_id` UNIQUE: nếu đã tồn tại thì bỏ qua |

### 5.5. Thời điểm publish: sau khi commit

order-service publish bằng `@TransactionalEventListener(phase = AFTER_COMMIT)`:
- Nếu DB rollback thì event **không bao giờ** được gửi, nên trên Kafka không có "đơn ma".
- Hạn chế: nếu service chết đúng lúc giữa commit và gửi thì mất event. Cách khắc phục chuẩn là **Transactional Outbox**: ghi event vào bảng `outbox` trong cùng transaction, rồi một tiến trình khác (hoặc Debezium) đẩy lên Kafka.

---

## 6. Sequence tổng thể (phần của payment-service và notification-service còn 🔜)

```mermaid
sequenceDiagram
    autonumber
    actor U as Client
    participant O as order-service
    participant P as product-service
    participant K as Kafka
    participant PAY as payment-service
    participant N as notification-service

    U->>O: POST /api/cart/items
    O->>P: GET /internal/products?ids=
    O->>O: INSERT/UPDATE cart_item
    U->>O: POST /api/orders
    O->>P: GET /internal/products?ids= (giá mới nhất)
    O->>O: INSERT orders (PENDING_PAYMENT) + order_item, DELETE cart_item
    O-)K: order-events: OrderPlaced
    K-)N: INSERT notification "Đặt hàng thành công"
    U->>O: POST /api/orders/{id}/payment
    O->>O: UPDATE orders -> PAYMENT_PROCESSING
    O-->>U: 202 Accepted
    O-)K: order-events: PaymentRequested
    K-)PAY: khóa ví, trừ tiền, INSERT wallet_transaction
    PAY-)K: payment-events: PaymentSucceeded / PaymentFailed
    K-)O: UPDATE orders -> PAID / PAYMENT_FAILED
    O-)K: order-events: OrderPaid / OrderPaymentFailed
    K-)N: INSERT notification
    U->>O: GET /api/orders/{id} (polling)
```

---

## 7. Mã lỗi

| HTTP | Khi nào |
|---|---|
| 400 | `quantity` ngoài khoảng 1..99, `productId` null |
| 401 | Thiếu Bearer token, hoặc token sai chữ ký, sai `iss`, hết hạn |
| 403 | Token hợp lệ nhưng thiếu role (`USER` cho giỏ, đơn; `ADMIN` cho `/api/admin/**`) |
| 404 | Đơn không tồn tại hoặc của user khác; sửa số lượng sản phẩm không có trong giỏ |
| 409 | Thanh toán đơn đang ở trạng thái không cho phép (ví dụ đã `PAID` hoặc đang `PAYMENT_PROCESSING`) |
| 422 | Giỏ trống khi đặt hàng; sản phẩm không tồn tại hoặc ngừng bán |
| 503 | product-service chết hoặc trả lời chậm (timeout kết nối 2 giây, đọc 3 giây) |

Body lỗi theo chuẩn RFC 9457 (ProblemDetail), ví dụ:
```json
{"title":"Unprocessable Content","status":422,"detail":"Gio hang dang trong","instance":"/api/orders"}
```

---

## 8. Việc còn lại

Phía order-service đã xong: Kafka event, `PaymentEventListener`, thanh toán thật (`requestPayment()`, trả 202), `markPaid()` / `markPaymentFailed()`, xác thực JWT.

1. Dựng payment-service (ví, `wallet`, `wallet_transaction`): nghe `PaymentRequested`, trừ ví, publish `PaymentSucceeded` / `PaymentFailed`. Trước khi có service này, đơn sẽ đứng ở `PAYMENT_PROCESSING`.
2. Dựng notification-service: nghe `OrderPlaced`, `OrderPaid`, `OrderPaymentFailed`.
3. Thêm auth-service vào `docker-compose.yaml` để order-service lấy được JWKS và token `client_credentials`.
