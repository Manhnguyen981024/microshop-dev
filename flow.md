# MicroShop: tổng quan luồng chạy

Bản tóm tắt ngắn, chỉ nói mỗi phần **làm gì**. Cần chi tiết hơn thì đọc [AUTH-SERVICE-FLOW.md](AUTH-SERVICE-FLOW.md) và [ORDER-SERVICE-FLOW.md](ORDER-SERVICE-FLOW.md).

**Mục lục**

1. [Bức tranh chung](#1-bức-tranh-chung)
2. [Luồng chính từ đầu đến cuối](#2-luồng-chính-từ-đầu-đến-cuối)
3. [Phần giống nhau ở các service](#3-phần-giống-nhau-ở-các-service)
4. [api-gateway](#4-api-gateway)
5. [auth-service](#5-auth-service)
6. [product-service](#6-product-service)
7. [order-service](#7-order-service)
8. [payment-service](#8-payment-service)
9. [notification-service](#9-notification-service)
10. [Kafka: ai gửi, ai nhận](#10-kafka-ai-gửi-ai-nhận)
11. [Docker và log](#11-docker-và-log)
12. [Vấn đề cần sửa](#12-vấn-đề-cần-sửa)

---

## 1. Bức tranh chung

```
Browser ──cookie──> api-gateway ──Bearer token──┬──> auth-service
                        │                       ├──> product-service <──REST── order-service
                      Redis                     ├──> order-service
                (session, rate limit)           ├──> payment-service
                                                └──> notification-service

order-service ──order-events──> Kafka ──> payment-service, notification-service
payment-service ──payment-events──> Kafka ──> order-service
```

| Service | Cổng | Database (cổng trên máy) | Nhiệm vụ |
|---|---|---|---|
| api-gateway | 8080 | Redis (6379) | Cổng vào duy nhất, giữ session đăng nhập |
| auth-service | 9000 | auth_db (5435) | Đăng nhập, cấp token, quản lý user |
| product-service | 8081 | product_db (5433) | Danh mục sản phẩm |
| order-service | 8082 | order_db (5434) | Giỏ hàng, đơn hàng |
| payment-service | 8083 | payment_db (5436) | Ví tiền, thanh toán |
| notification-service | 8084 | notification_db (5437) | Thông báo cho user |

Hai cách các service nói chuyện:

- **REST**: cần kết quả ngay. Ví dụ: order hỏi product giá sản phẩm.
- **Kafka**: gửi rồi làm việc khác, kết quả về sau. Ví dụ: thanh toán, thông báo.

## 2. Luồng chính từ đầu đến cuối

### 2.1. Đăng nhập

1. User mở trang cần đăng nhập, gateway chuyển browser sang auth-service.
2. User đăng nhập bằng GitHub hoặc tài khoản demo.
3. auth-service trả một `code` dùng một lần về gateway.
4. Gateway đổi `code` lấy token, cất token vào session trong Redis.
5. Browser chỉ nhận cookie session, **không bao giờ thấy token**.

### 2.2. Gọi API

1. Browser gửi request kèm cookie.
2. Gateway kiểm tra đăng nhập, CSRF, rate limit.
3. Gateway bỏ cookie, gắn `Authorization: Bearer <token>`, chuyển tới service.
4. Service tự kiểm tra lại token bằng public key của auth-service.
5. Service lấy user từ token: `sub` là id, `roles` là quyền.

### 2.3. Mua hàng

```
1. Thêm vào giỏ   POST /api/cart/items            order hỏi product: còn bán không? -> lưu giỏ
2. Đặt hàng       POST /api/orders                order lấy giá mới nhất -> tạo đơn, xóa giỏ
                                                  -> OrderPlaced -> notification: "Đặt hàng thành công"
3. Thanh toán     POST /api/orders/{id}/payment   đơn thành PAYMENT_PROCESSING, trả 202 ngay
                                                  -> PaymentRequested -> payment kiểm tra ví
4a. Đủ tiền       trừ ví -> PaymentSucceeded -> đơn PAID           -> OrderPaid          -> notification
4b. Thiếu tiền    PaymentFailed              -> đơn PAYMENT_FAILED -> OrderPaymentFailed -> notification
5. Xem kết quả    GET /api/orders/{id}            client hỏi lại định kỳ
```

### 2.4. Trạng thái đơn hàng

```
PENDING_PAYMENT ──> PAYMENT_PROCESSING ──> PAID (kết thúc)
                        │        ▲
                        ▼        │ thanh toán lại
                      PAYMENT_FAILED
```

## 3. Phần giống nhau ở các service

Đọc một lần ở đây, các mục sau không nhắc lại.

**Các tầng code**

| Tầng | Làm gì |
|---|---|
| `controller` | Nhận request, kiểm tra dữ liệu, gọi service |
| `service` / `service/impl` | Xử lý nghiệp vụ |
| `repository` | Đọc/ghi database |
| `entity` | Ánh xạ bảng |
| `dto` | Dữ liệu vào/ra của API |
| `messaging`, `event` | Gửi/nhận Kafka và định dạng message |
| `exception/GlobalExceptionHandler` | Đổi lỗi thành mã HTTP (404, 409, 422...) |
| `config/OpenApiConfig` | Thông tin hiển thị trên Swagger |

**`SecurityConfig` của product, order, payment, notification**

| Phần | Làm gì |
|---|---|
| `permitAll` | Mở health và tài liệu API |
| `hasRole` / `authenticated` | Yêu cầu quyền hoặc đăng nhập |
| `oauth2ResourceServer` | Kiểm tra Bearer token |
| `STATELESS` | Không tạo session, mỗi request tự mang token |
| `csrf.disable` | Không cần CSRF vì không dùng cookie |

**`application.yaml`**

`${TEN_BIEN:gia_tri}` nghĩa là lấy biến môi trường, không có thì dùng giá trị sau dấu `:`.

| Config | Ý nghĩa |
|---|---|
| `server.port` | Cổng chạy |
| `threads.virtual` | Dùng virtual thread, chịu nhiều request hơn |
| `datasource` | Địa chỉ và tài khoản database |
| `jpa...ddl-auto: validate` | Chỉ kiểm tra bảng khớp code, không tự sửa bảng |
| `flyway` | Tự chạy file SQL trong `db/migration` để tạo bảng |
| `resourceserver.jwt` | Token phải do ai cấp (`issuer-uri`), lấy public key ở đâu (`jwk-set-uri`) |
| `authorities-claim-name`, `authority-prefix` | Đổi `roles: ["ADMIN"]` thành `ROLE_ADMIN` |
| `kafka.producer.acks: all` | Broker ghi xong mới tính là gửi thành công |
| `kafka.consumer.group-id` | Tên nhóm nhận. Mỗi nhóm nhận đủ mọi message |
| `auto-offset-reset: earliest` | Nhóm mới thì đọc từ message đầu tiên |
| `management` | Mở endpoint health, info |
| `logging` | Mức log. `LOG_FORMAT=ecs` thì in JSON cho ELK |

**`KafkaConfig` (order, payment, notification)**

| Method | Làm gì |
|---|---|
| `kafkaErrorHandler` | Lỗi thì thử lại 3 lần, cách 1 giây. Vẫn lỗi thì đẩy sang topic `<tên>-dlt`. JSON hỏng thì không thử lại |
| `orderEventsTopic` / `paymentEventsTopic` | Tạo topic của mình (order và payment) |

## 4. api-gateway

### `SecurityConfig`

| Method | Làm gì |
|---|---|
| `securityWebFilterChain` | Khai báo toàn bộ luật bảo mật |
| `entryPoint` | Chưa đăng nhập: `/api/**` trả 401, trang khác chuyển sang login |
| `csrfRequiredMatcher` | Chỉ bắt CSRF với request ghi dữ liệu dùng cookie |
| `csrfCookieWebFilter` | Đảm bảo cookie `XSRF-TOKEN` được gửi về browser |
| `pkceResolver` | Thêm PKCE, trộm được `code` cũng không đổi được token |
| `oidcUserService` | Login browser: đổi `roles` thành quyền |
| `bearerTokenConverter` | Tương tự, cho Postman/curl |
| `oidcLogoutHandler` | Tạo bộ xử lý logout |

### Lớp khác

| Lớp / method | Làm gì |
|---|---|
| `OidcLogoutHandler.onLogoutSuccess` | Logout gateway xong thì logout luôn auth-service |
| `RateLimitConfig.userKeyResolver` | Đếm request theo user, chưa login thì theo IP |
| `FallbackController.fallback` | Service chết hoặc chậm thì trả 503 |
| `GatewayController.me` | `/api/me`: ai đang đăng nhập |

### `application.yaml`

| Config | Ý nghĩa |
|---|---|
| `spring.session` | Session lưu ở Redis, hết hạn sau 30 phút không hoạt động |
| `oauth2.client` | Thông tin để login với auth-service |
| `httpclient` | Chờ kết nối 2s, chờ phản hồi 5s |
| `RemoveRequestHeader=Cookie` | Không gửi cookie xuống service |
| `SaveSession` | Lưu session trước khi chuyển tiếp |
| `TokenRelay` | Lấy token trong session, gắn vào header |
| `RequestRateLimiter` | 20 request/giây, dồn tối đa 40, vượt thì 429 |
| `CircuitBreaker` | Service lỗi thì chuyển sang fallback |
| `Retry` | Thử lại 2 lần, chỉ GET của product |
| `resilience4j` | Lỗi từ 50% trong 10 lần gần nhất thì ngắt 10s |

| Đường dẫn | Tới service |
|---|---|
| `/api/users/**`, `/api/admin/users/**` | auth |
| `/api/products/**` | product |
| `/api/cart/**`, `/api/orders/**`, `/api/admin/orders/**` | order |
| `/api/wallet/**` | payment |
| `/api/notifications/**` | notification |

## 5. auth-service

### Ba lớp lọc bảo mật (kiểm tra theo thứ tự)

| Thứ tự | Method | Dùng cho |
|---|---|---|
| 1 | `authorizationServerSecurityFilterChain` | Endpoint OAuth2: `/oauth2/authorize`, `/oauth2/token`... |
| 2 | `apiSecurityFilterChain` | `/api/**`: cần Bearer token, `/api/admin/**` cần ADMIN |
| 3 | `loginSecurityFilterChain` | Còn lại: trang login, GitHub, form |

### `AuthorizationServerConfig`

| Method | Làm gì |
|---|---|
| `registeredClientRepository` | Lưu danh sách ứng dụng được phép xin token |
| `authorizationService` | Lưu code và token đã cấp vào DB |
| `authorizationConsentService` | Lưu việc user đồng ý cấp quyền |
| `jwkSource` | Cung cấp khóa để ký token |
| `jwtDecoder` | Kiểm tra token do chính mình cấp |
| `authorizationServerSettings` | Cố định tên người cấp token (`iss`) |

### Lớp khác

| Lớp / method | Làm gì |
|---|---|
| `WebSecurityConfig.passwordEncoder` | Băm mật khẩu bằng bcrypt |
| `WebSecurityConfig.rolesConverter` | Đổi `roles` trong token thành quyền |
| `BootstrapData.run` | Lúc khởi động: đăng ký gateway và order-service, tạo tài khoản demo |
| `AuthProperties` | Đọc config `microshop.auth` |
| `JwtTokenCustomizer.customize` | Thêm id, tên, `roles` vào token trước khi ký |
| `GithubOAuth2UserService.loadUser` | Lấy hồ sơ GitHub, tạo hoặc cập nhật user |
| `LocalUserDetailsService.loadUserByUsername` | Tìm tài khoản demo khi login bằng form |
| `SigningKeyServiceImpl.getOrCreateSigningKey` | Lấy khóa ký trong DB, chưa có thì tạo |

### `UserServiceImpl`

| Method | Làm gì |
|---|---|
| `getProfile` | Xem hồ sơ của mình |
| `findAll` | Danh sách user (ADMIN) |
| `changeRoles` | Đổi quyền. Có hiệu lực ở lần cấp token kế tiếp |
| `loginWithGithub` | Lần đầu thì tạo user, lần sau cập nhật hồ sơ |
| `createLocalUserIfMissing` | Tạo tài khoản demo nếu chưa có |

### API

| API | Làm gì |
|---|---|
| `GET /api/users/me` | Hồ sơ của tôi |
| `GET /api/admin/users` | Danh sách user (ADMIN) |
| `PUT /api/admin/users/{id}/roles` | Đổi quyền (ADMIN) |

### `application.yml`

| Config | Ý nghĩa |
|---|---|
| `cookie.name: MS_AUTH_SESSION` | Đặt tên riêng để không đè cookie của gateway |
| `client.registration.github` | Client id/secret để login GitHub |
| `microshop.auth.issuer` | Địa chỉ ghi trong mọi token |
| `admin-github-logins` | Tài khoản GitHub được làm ADMIN ở lần login đầu |
| `demo-users` | Bật tài khoản demo `user/user`, `admin/admin` |
| `gateway`, `order-service` | Thông tin 2 ứng dụng được xin token |

Thời hạn (trong `BootstrapData`): access token 5 phút, refresh token 8 giờ.

## 6. product-service

`SecurityConfig`: ai cũng xem được sản phẩm. Thêm/sửa/xóa cần ADMIN, đặt bằng `@PreAuthorize` ở controller.

| API | Method trong `ProductServiceImpl` | Làm gì |
|---|---|---|
| `GET /api/products` | `search` | Tìm sản phẩm đang bán, có phân trang |
| `GET /api/products/{id}` | `getById` | Xem chi tiết |
| `POST /api/products` | `create` | Tạo mới, trùng SKU thì 409 |
| `PUT /api/products/{id}` | `update` | Sửa, không đổi SKU |
| `DELETE /api/products/{id}` | `delete` | Xóa mềm: chỉ đánh dấu ngừng bán |
| `GET /internal/products?ids=` | `getByIds` | Cho order-service lấy nhiều sản phẩm một lần, cần token, không có route ở gateway |

`application.yaml`: chỉ có phần chung ở mục 3.

## 7. order-service

`SecurityConfig`: giỏ và đơn cần USER, `/api/admin/**` cần ADMIN.

### `ProductClientConfig`

| Method | Làm gì |
|---|---|
| `authorizedClientManager` | Xin và giữ token riêng của order-service |
| `productClient` | Tạo client gọi product-service, tự gắn token, chờ kết nối 2s, chờ đọc 3s |

### Giỏ hàng (`CartServiceImpl`)

| API | Method | Làm gì |
|---|---|---|
| `GET /api/cart` | `view` | Lấy giỏ, hỏi product tên và giá, tính tổng |
| `POST /api/cart/items` | `add` | Kiểm tra còn bán, thêm hoặc cộng dồn |
| `PUT /api/cart/items/{productId}` | `updateQuantity` | Đổi số lượng |
| `DELETE /api/cart/items/{productId}` | `remove` | Bỏ một sản phẩm |
| `DELETE /api/cart` | `clear` | Xóa hết giỏ |

### Đơn hàng (`OrderServiceImpl`)

| Gọi từ | Method | Làm gì |
|---|---|---|
| `POST /api/orders` | `checkout` | Lấy giá mới nhất, tạo đơn, xóa giỏ, gửi `OrderPlaced` |
| `GET /api/orders` | `findMine` | 50 đơn gần nhất của tôi |
| `GET /api/orders/{id}` | `getMine` | Chi tiết đơn, đơn của người khác thì 404 |
| `POST /api/orders/{id}/payment` | `requestPayment` | Đổi sang PAYMENT_PROCESSING, gửi `PaymentRequested` |
| `GET /api/admin/orders` | `findAll` | 100 đơn gần nhất (ADMIN) |
| Kafka `PaymentSucceeded` | `markPaid` | Đổi sang PAID, gửi `OrderPaid` |
| Kafka `PaymentFailed` | `markPaymentFailed` | Đổi sang PAYMENT_FAILED, gửi `OrderPaymentFailed` |

### Kafka và entity

| Lớp / method | Làm gì |
|---|---|
| `OrderEventPublisher.publish` | Ghi nhớ event, chưa gửi |
| `OrderEventPublisher.sendAfterCommit` | DB lưu xong mới gửi thật lên Kafka |
| `PaymentEventListener.onPaymentEvent` | Nhận kết quả thanh toán, cập nhật đơn |
| `Order.moveTo` | Đổi trạng thái, không hợp lệ thì từ chối |
| `Order.version` | Hai bên cùng sửa một đơn thì một bên báo lỗi, không ghi đè |
| `OrderItem` | Chụp lại tên và giá lúc đặt, sau này đổi giá không ảnh hưởng |

### `application.yaml` (phần riêng)

| Config | Ý nghĩa |
|---|---|
| `oauth2.client...order-service` | Tự xin token (`client_credentials`) để gọi product |
| `microshop.product-service-url` | Địa chỉ product-service |

## 8. payment-service

`SecurityConfig`: `/api/wallet/**` cần USER. Thanh toán **không có REST API**, chỉ chạy qua Kafka.

### `WalletServiceImpl`

| Gọi từ | Method | Làm gì |
|---|---|---|
| `GET /api/wallet` | `getWallet` | Xem số dư, chưa có ví thì tạo |
| `GET /api/wallet/transactions` | `history` | 50 giao dịch gần nhất |
| `POST /api/wallet/top-up` | `topUp` | Nạp tiền demo |
| Kafka `PaymentRequested` | `pay` | Trừ tiền, trả kết quả |

**`pay` chạy theo thứ tự:**

1. Event này đã xử lý rồi? Gửi lại kết quả cũ, không trừ tiền lần nữa.
2. Đơn này đã trả tiền rồi? Bỏ qua.
3. Khóa ví để hai thanh toán cùng lúc phải xếp hàng.
4. Thiếu tiền: ghi giao dịch thất bại, trả `PaymentFailed`.
5. Đủ tiền: trừ ví, ghi giao dịch, trả `PaymentSucceeded`.

### Kafka

| Method | Làm gì |
|---|---|
| `OrderEventListener.onOrderEvent` | Chỉ xử lý `PaymentRequested`, bỏ qua event khác |
| `PaymentEventPublisher.publish` | Gửi kết quả và chờ Kafka xác nhận |

### `application.yaml` (phần riêng)

| Config | Ý nghĩa |
|---|---|
| `microshop.wallet.initial-balance` | Ví mới có sẵn 20 triệu |
| `microshop.wallet.max-top-up` | Mỗi lần nạp tối đa 50 triệu |

## 9. notification-service

`SecurityConfig`: `/api/notifications/**` cần USER.

| Gọi từ | Method | Làm gì |
|---|---|---|
| `GET /api/notifications` | `findMine` | 30 thông báo mới nhất của tôi |
| Kafka `order-events` | `handle` | Tạo thông báo, event trùng thì bỏ qua |

| Event | Thông báo |
|---|---|
| `OrderPlaced` | Đặt hàng thành công |
| `OrderPaid` | Thanh toán thành công |
| `OrderPaymentFailed` | Thanh toán thất bại |
| `PaymentRequested` | Bỏ qua |

Hiện chỉ lưu DB và ghi log, chưa gửi email hay SMS. `application.yaml` chỉ có phần chung ở mục 3.

## 10. Kafka: ai gửi, ai nhận

| Topic | Event | Gửi | Nhận và xử lý |
|---|---|---|---|
| `order-events` | `OrderPlaced` | order | notification |
| `order-events` | `PaymentRequested` | order | payment |
| `order-events` | `OrderPaid` | order | notification |
| `order-events` | `OrderPaymentFailed` | order | notification |
| `payment-events` | `PaymentSucceeded` | payment | order |
| `payment-events` | `PaymentFailed` | payment | order |

- **Key là `orderId`**: các event của cùng một đơn giữ đúng thứ tự.
- **Có thể nhận trùng**: payment và notification kiểm tra `eventId`, order kiểm tra trạng thái đơn.

## 11. Docker và log

| Lệnh | Làm gì |
|---|---|
| `docker compose up -d --build` | Chạy tất cả, trừ ELK |
| `docker compose --profile observability up -d` | Chạy thêm ELK |
| `docker compose down -v` | Tắt và **xóa hết dữ liệu** |

| Địa chỉ | Là gì |
|---|---|
| http://localhost:8080 | Trang chính |
| http://localhost:8080/swagger-ui.html | Tài liệu API (product, order) |
| http://localhost:8090 | Kafka UI |
| http://localhost:5601 | Kibana, xem log |

**Đường đi của log:** service in JSON → Filebeat đọc → Logstash tách field → Elasticsearch lưu → Kibana hiển thị.

Log lúc xử lý Kafka có gắn `orderId`, nên tìm `orderId` trong Kibana sẽ thấy phần lớn hành trình của đơn.

## 12. Vấn đề cần sửa

Tìm thấy khi đọc code, **chưa sửa** và chưa chạy thử để xác nhận.

| Mức | Ở đâu | Vấn đề | Cách sửa |
|---|---|---|---|
| Cao | `GithubOAuth2UserService.java:36` | Ghi access token GitHub ra log, có thể vào cả ELK | Xóa dòng log |
| Cao | `docker-compose.yaml`, notification-service | App chạy cổng 8084 nhưng ports và healthcheck dùng 8083: container bị báo unhealthy, máy ngoài không gọi được cổng 8084 | Đổi thành `8084:8084` và healthcheck `8084` |
| Cao | `KafkaConfig` của order, payment, notification | Topic `-dlt` không được tạo, mà Kafka tắt tự tạo topic: message lỗi không đẩy đi được và có thể làm kẹt hàng đợi | Khai báo thêm `NewTopic` cho các topic `-dlt` |
| Vừa | `OrderEventPublisher` | Lưu DB xong mà gửi Kafka hỏng thì mất event, đơn kẹt ở PAYMENT_PROCESSING | Dùng Transactional Outbox |
| Vừa | gateway `application.yaml:97,102` | Route notification dùng cổng mặc định 8083, circuit breaker và fallback của payment | Đổi sang 8084 và tên notification |
| Thấp | `application.yaml` của gateway, product, order, payment | `SecurityConfig` mở `/actuator/prometheus` nhưng yaml chưa bật | Thêm `prometheus` vào `include`, kèm thư viện Prometheus nếu `pom.xml` chưa có |
| Thấp | gateway `application.yaml:61`, `ProductClientConfig`, `InternalProductController`, `AdminOrderController` | Comment "chưa có xác thực" đã cũ | Cập nhật comment |
