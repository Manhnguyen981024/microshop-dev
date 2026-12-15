# Auth-Service: luồng đăng nhập, ký JWT và verify

Tài liệu mô tả toàn bộ luồng của auth-service: **user đăng nhập thì gọi API nào, request đi qua filter, class, method nào, ghi vào bảng nào, JWT được ký ra sao, và các service khác verify token như thế nào**.

> **Phạm vi.** Code nằm ở `microshop-dev/auth-service`, chép nguyên từ project gốc `microshop/auth-service`.
> Luồng bên dưới bao gồm cả phần của api-gateway, order-service và product-service **theo project gốc**. Ở bản dev, các service này chưa nối với auth-service: order-service vẫn đọc user từ header `X-User-Id`.

---

## 0. Các bên tham gia

| Thành phần | Địa chỉ | Vai trò OAuth2 | Lưu trạng thái ở đâu |
|---|---|---|---|
| Browser (React) | — | User-agent | Cookie `SESSION` (gateway), cookie `MS_AUTH_SESSION` (auth-service) |
| **api-gateway** | `:8080` | OAuth2 **Client** (`api-gateway`) và Resource Server | Session trên Redis |
| **auth-service** | `:9000` | **Authorization Server**, đồng thời là OAuth2 Client của GitHub | PostgreSQL `auth_db`, HTTP session trong RAM Tomcat |
| GitHub | github.com | Identity Provider bên ngoài | — |
| product / order / notification | `:8081` / `:8082` / `:8084` | **Resource Server** | Chỉ cache JWKS |

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant G as api-gateway :8080
    participant A as auth-service :9000
    participant GH as GitHub
    participant S as order-service :8082
    participant P as product-service :8081

    B->>G: GET /oauth2/authorization/microshop
    G-->>B: 302 /oauth2/authorize (state, nonce, code_challenge)
    B->>A: GET /oauth2/authorize
    A-->>B: 302 /login (lưu request vào session)
    B->>A: Login (GitHub hoặc form)
    A->>GH: Đổi code, GET api.github.com/user
    A-->>B: 302 /oauth2/authorize (đã đăng nhập) rồi 302 về gateway ?code=
    B->>G: GET /login/oauth2/code/microshop?code&state
    G->>A: POST /oauth2/token (code + code_verifier + Basic secret)
    A-->>G: access_token (JWT), refresh_token, id_token
    G->>A: GET /oauth2/jwks, GET /userinfo
    G-->>B: Set-Cookie SESSION, 302 /
    B->>G: POST /api/orders (cookie + X-XSRF-TOKEN)
    G->>S: TokenRelay: Authorization Bearer JWT
    S->>A: GET /oauth2/jwks (chỉ lần đầu hoặc khi gặp kid lạ)
    S->>A: POST /oauth2/token (client_credentials)
    S->>P: GET /internal/products (Bearer, roles=[SERVICE])
```

---

## 1. Khởi động auth-service (chạy một lần)

1. **Flyway** chạy `V1`, `V2`, `V3` để tạo `app_user`, `app_user_role`, `oauth2_registered_client`, `oauth2_authorization`, `oauth2_authorization_consent` và `signing_key`. Sau đó Hibernate chạy `ddl-auto: validate`, chỉ kiểm tra entity có khớp schema.
2. **Bean `jwkSource`** (`AuthorizationServerConfig.jwkSource`) gọi `SigningKeyService.getOrCreateSigningKey()` (`SigningKeyServiceImpl`):
   - `SigningKeyRepository.findFirstByOrderByCreatedAtDesc()`, tức `SELECT ... FROM signing_key ORDER BY created_at DESC LIMIT 1`.
   - Nếu có bản ghi thì `toRsaKey()`: giải mã Base64, dựng `X509EncodedKeySpec` (public) và `PKCS8EncodedKeySpec` (private), rồi tạo `RSAKey` của Nimbus với `keyID = kid`.
   - Nếu chưa có thì `createAndStore()`: `KeyPairGenerator("RSA").initialize(2048)`, `kid = UUID`, rồi `signingKeyRepository.save(new SigningKey(...))`: **INSERT `signing_key`**.
   - Kết quả bọc trong `JWKSet` và giữ **trong RAM**.
   - Khóa nằm trong DB nên restart auth-service **không làm vô hiệu** các token đang lưu hành.
3. **`BootstrapData.run()`** chạy trong `@Transactional` và idempotent (chỉ tạo khi chưa có):
   - `registerGatewayClient()` **INSERT `oauth2_registered_client`** cho client `api-gateway`:
     - secret hash bcrypt, dạng `{bcrypt}$2a$10$...`
     - grant type `authorization_code` và `refresh_token`
     - `requireProofKey = true` (bắt buộc PKCE), `requireAuthorizationConsent = false`
     - access token 5 phút, refresh token 8 giờ, `reuseRefreshTokens = false` (xoay vòng refresh token)
   - `registerOrderServiceClient()` tạo client `order-service`: grant `client_credentials`, scope `product.read`.
   - `userService.createLocalUserIfMissing("user" | "admin", ...)` **INSERT `app_user`** (provider `LOCAL`, password bcrypt) và **INSERT `app_user_role`**.

### Cấu trúc code (3 tầng: controller → service → repository)

```
com.microshop.auth
├── AuthServiceApplication
├── controller/          Nhận request, validate, gọi service. Không chứa nghiệp vụ
│   ├── LoginController          GET /login (trang Thymeleaf)
│   └── UserController           /api/users/me, /api/admin/users, PUT /api/admin/users/{id}/roles
├── service/             Nghiệp vụ. Controller và lớp security chỉ phụ thuộc vào interface
│   ├── UserService, SigningKeyService
│   ├── impl/
│   │   ├── UserServiceImpl          tra cứu user, đổi role, tạo/cập nhật user GitHub, tạo user demo
│   │   └── SigningKeyServiceImpl    sinh/nạp khóa RSA ký JWT
│   └── security/        Cài đặt các interface của Spring Security, gọi xuống UserService
│       ├── GithubOAuth2UserService  profile GitHub → UserService.loginWithGithub → principal
│       ├── LocalUserDetailsService  form login: UserService.findLocalUser → UserDetails
│       └── JwtTokenCustomizer       thêm claim roles, preferred_username... trước khi ký JWT
├── repository/          Spring Data JPA
│   ├── AppUserRepository        bảng app_user, app_user_role
│   └── SigningKeyRepository     bảng signing_key
├── entity/              AppUser, SigningKey, Role, AuthProvider
├── dto/                 UserResponse, ChangeRolesRequest
├── exception/           UserNotFoundException, GlobalExceptionHandler (404 dạng ProblemDetail)
└── config/              AuthorizationServerConfig, WebSecurityConfig, BootstrapData, AuthProperties, OpenApiConfig
```

> Các bảng `oauth2_*` không có entity: Spring Authorization Server tự đọc ghi qua `JdbcRegisteredClientRepository`, `JdbcOAuth2AuthorizationService` và `JdbcOAuth2AuthorizationConsentService` (khai báo trong `AuthorizationServerConfig`).

### Ba SecurityFilterChain trong auth-service

| Order | Bean | Áp dụng cho | Cơ chế |
|---|---|---|---|
| 1 | `AuthorizationServerConfig.authorizationServerSecurityFilterChain` | `/oauth2/*`, `/userinfo`, `/connect/logout`, `/.well-known/*` | Session. Chưa login mà là request HTML thì redirect `/login`. `/userinfo` nhận Bearer JWT |
| 2 | `WebSecurityConfig.apiSecurityFilterChain` | `/api/**` | Stateless, Bearer JWT, `/api/admin/**` cần `ROLE_ADMIN` |
| 3 | `WebSecurityConfig.loginSecurityFilterChain` | Phần còn lại (`/login`, `/oauth2/authorization/github`, ...) | Session: `formLogin` và `oauth2Login` (GitHub) |

---

## 2. Browser bắt đầu đăng nhập ở gateway

Frontend gọi `LOGIN_URL = '/oauth2/authorization/microshop'`. Một request HTML chưa đăng nhập cũng bị `SecurityConfig.entryPoint()` của gateway redirect tới đúng URL này.

Ở gateway (WebFlux), `OAuth2AuthorizationRequestRedirectWebFilter` dùng bean `pkceResolver` (`DefaultServerOAuth2AuthorizationRequestResolver` + `OAuth2AuthorizationRequestCustomizers.withPkce()`):

- Sinh `state` (chống CSRF ở callback), `nonce` (vì có scope `openid`) và `code_verifier`, rồi tính `code_challenge = BASE64URL(SHA256(code_verifier))`.
- **Lưu `OAuth2AuthorizationRequest` vào WebSession**, tức là vào **Redis**.
- 302 tới `authorization-uri`. Đây là URL **public** vì browser là bên đi theo redirect:

```
http://localhost:9000/oauth2/authorize?response_type=code&client_id=api-gateway
  &scope=openid profile email&state=...&redirect_uri=http://localhost:8080/login/oauth2/code/microshop
  &nonce=...&code_challenge=...&code_challenge_method=S256
```

## 3. `/oauth2/authorize` khi user chưa đăng nhập

Request khớp **chain 1** (`securityMatcher(as.getEndpointsMatcher())`):

- `AuthorizationFilter` thấy `anyRequest().authenticated()` mà user đang là anonymous, nên ném lỗi.
- `ExceptionTranslationFilter` nhận lỗi:
  - **Lưu nguyên URL `/oauth2/authorize?...`** vào `HttpSessionRequestCache` (session `MS_AUTH_SESSION`).
  - Gọi `LoginUrlAuthenticationEntryPoint("/login")`, vì request có `Accept: text/html`.
- Kết quả: 302 về `/login`.

`GET /login` khớp **chain 3** và được `permitAll`. `LoginController.login()` trả template `login.html`, gồm nút GitHub và form demo.

> Cookie session đặt tên `MS_AUTH_SESSION` (trong `application.yml`). Cookie không phân biệt cổng, nên nếu gateway `:8080` và auth `:9000` cùng dùng `JSESSIONID` trên `localhost` thì hai session sẽ ghi đè nhau.

## 4a. Đăng nhập bằng GitHub (federated login)

Ở bước này auth-service là **OAuth2 Client của GitHub**, xử lý trong chain 3 (`oauth2Login`).

1. User bấm nút, trình duyệt gọi `GET /oauth2/authorization/github`.
   - `OAuth2AuthorizationRequestRedirectFilter` lưu authorization request (kèm `state`) vào session, qua `HttpSessionOAuth2AuthorizationRequestRepository`.
   - 302 tới `https://github.com/login/oauth/authorize?client_id=...&scope=read:user user:email&state=...&redirect_uri=http://localhost:9000/login/oauth2/code/github`.
2. User đồng ý, GitHub gọi về `GET /login/oauth2/code/github?code=...&state=...`.
3. `OAuth2LoginAuthenticationFilter` so `state`, rồi giao cho `OAuth2LoginAuthenticationProvider`:
   - `POST https://github.com/login/oauth/access_token` để lấy access token **opaque** của GitHub.
   - Gọi **`GithubOAuth2UserService.loadUser(request)`** (`@Transactional`):
     - `delegate.loadUser()` gọi `DefaultOAuth2UserService`, tức `GET https://api.github.com/user`, để lấy `id`, `login`, `name`, `email`, `avatar_url`.
     - Gọi **`UserService.loginWithGithub(githubId, login, name, email, avatarUrl)`** (`UserServiceImpl`, `@Transactional`). Nghiệp vụ nằm ở đây, `GithubOAuth2UserService` chỉ chuyển dữ liệu:
     - `userRepository.findByProviderAndProviderUserId(GITHUB, githubId)` khớp theo **ID số của GitHub**, nên user đổi username GitHub vẫn là một tài khoản.
     - Nếu là lần đầu:
       - `isAdminGithubLogin(login)` (biến `ADMIN_GITHUB_LOGINS`) quyết định role: `{USER, ADMIN}` hoặc `{USER}`.
       - `uniqueUsername(login)` thêm hậu tố `-github` nếu trùng với user LOCAL.
       - `AppUser.github(...)` rồi `userRepository.save()`: **INSERT `app_user` và `app_user_role`**.
     - `user.updateProfile(...)` và `user.markLogin()`: JPA dirty checking **UPDATE `app_user`** (profile, `last_login_at`) khi commit.
     - Trả về `DefaultOAuth2User` với authorities `ROLE_*`, attributes `{microshop_user_id, login}` và **name attribute là `microshop_user_id`**. Từ đây `principal.getName()` là UUID nội bộ.
4. Nếu thành công:
   - `OAuth2AuthenticationToken` được lưu vào HTTP session (session id được đổi để chống session fixation).
   - Access token GitHub **không bao giờ được chuyển cho service nào khác**.
   - `SavedRequestAwareAuthenticationSuccessHandler` redirect về **URL `/oauth2/authorize?...` đã lưu ở bước 3**.

## 4b. Đăng nhập bằng form (tài khoản demo)

1. `POST /login` (`username`, `password`, `_csrf`) đi qua `UsernamePasswordAuthenticationFilter` rồi `DaoAuthenticationProvider`.
2. Provider gọi **`LocalUserDetailsService.loadUserByUsername()`**:
   - `userService.findLocalUser(username)`, chỉ chấp nhận `provider == LOCAL`.
   - Trả về `User` chuẩn của Spring (password hash, `disabled = !enabled`, `ROLE_*`).
3. `DelegatingPasswordEncoder.matches()` đọc prefix `{bcrypt}` rồi so mật khẩu bằng bcrypt.
4. `UsernamePasswordAuthenticationToken` được lưu vào session. **Principal name là `username`**, không phải UUID.
5. Redirect về `/oauth2/authorize?...` đã lưu.

> Form login **không cập nhật `last_login_at`**. Chỉ luồng GitHub gọi `markLogin()`.

## 5. `/oauth2/authorize` khi đã đăng nhập: cấp authorization code

Chain 1 cho qua. **`OAuth2AuthorizationEndpointFilter`** cùng `OAuth2AuthorizationCodeRequestAuthenticationProvider` xử lý:

1. `RegisteredClientRepository.findByClientId("api-gateway")`, tức `SELECT oauth2_registered_client`.
2. Kiểm tra các điều kiện:
   - `redirect_uri` phải khớp **chính xác** giá trị đã đăng ký.
   - Scope phải nằm trong danh sách được phép.
   - Phải có `code_challenge` (vì `requireProofKey = true`), method `S256`.
3. `requireAuthorizationConsent = false` nên bỏ qua màn hình consent. Bảng `oauth2_authorization_consent` **không được dùng**.
4. Sinh **authorization code**: chuỗi ngẫu nhiên base64url, sống 5 phút.
5. **INSERT `oauth2_authorization`**:

| Cột | Giá trị |
|---|---|
| `registered_client_id` | id của client `api-gateway` |
| `principal_name` | UUID (login GitHub) hoặc `username` (login form) |
| `authorization_grant_type` | `authorization_code` |
| `authorized_scopes` | `openid,profile,email` |
| `authorization_code_value` | mã code |
| `attributes` | JSON (Jackson) chứa **object `Authentication` của user** và `OAuth2AuthorizationRequest` (có `code_challenge`, `nonce`) |
| `state` | state |

   Vì `attributes` được serialize bằng Jackson (có allowlist), code cố ý trả về các kiểu chuẩn `DefaultOAuth2User` và `User`.
6. 302 về `http://localhost:8080/login/oauth2/code/microshop?code=...&state=...`.

## 6. Gateway đổi code lấy token

Ở gateway, `OAuth2LoginAuthenticationWebFilter`:

1. So `state` với giá trị trong Redis.
2. Giao cho `OidcAuthorizationCodeReactiveAuthenticationManager`, gọi `WebClientReactiveAuthorizationCodeTokenResponseClient`.
3. Gọi **server tới server** qua URL nội bộ:

```
POST http://auth-service:9000/oauth2/token
Authorization: Basic base64(api-gateway:gateway-secret)
grant_type=authorization_code&code=...&redirect_uri=...&code_verifier=...
```

Ở auth-service, request đi qua chain 1:

**a. `OAuth2ClientAuthenticationFilter`: xác thực client**
- `ClientSecretAuthenticationProvider` dùng `passwordEncoder.matches("gateway-secret", "{bcrypt}...")`.
- `CodeVerifierAuthenticator` kiểm tra PKCE: `BASE64URL(SHA256(code_verifier)) == code_challenge` đã lưu. Kẻ trộm được code nhưng không có verifier thì không đổi được token.

**b. `OAuth2TokenEndpointFilter` gọi `OAuth2AuthorizationCodeAuthenticationProvider`**
- `authorizationService.findByToken(code, CODE)` chạy `SELECT oauth2_authorization WHERE authorization_code_value = ?`.
- Kiểm tra code còn hạn, chưa dùng, đúng client.
- Lấy lại `Authentication` của user từ cột `attributes`.
- Sinh token bằng `DelegatingOAuth2TokenGenerator`:
  - access token: `JwtGenerator` (mục 7)
  - refresh token: `OAuth2RefreshTokenGenerator`, chuỗi **opaque** ngẫu nhiên (không phải JWT)
  - ID token: `JwtGenerator` với token type `id_token`
- **UPDATE `oauth2_authorization`**:
  - ghi `access_token_value` (toàn bộ JWT), `refresh_token_value`, `oidc_id_token_value` cùng thời điểm phát hành và hết hạn
  - đánh dấu code `invalidated = true` trong `authorization_code_metadata`, nên code chỉ dùng được một lần
- Response:

```json
{ "access_token":"eyJ...", "refresh_token":"...", "id_token":"eyJ...",
  "token_type":"Bearer", "expires_in":299, "scope":"openid profile email" }
```

## 7. Quá trình ký JWT

Thứ tự bên trong `JwtGenerator.generate(context)`:

```
1. Dựng claims mặc định:
     iss = AuthorizationServerSettings.issuer  (= "http://localhost:9000", cố định qua AUTH_ISSUER)
     sub = principal.getName()                 (UUID hoặc username)
     aud = ["api-gateway"]
     iat, nbf = now ; exp = now + 5 phút
     jti = UUID ngẫu nhiên
     scope = ["openid","profile","email"]       (chỉ có ở access token)
     ID token có thêm: azp, nonce, auth_time, sid
   Header: alg = RS256

2. Gọi OAuth2TokenCustomizer<JwtEncodingContext>  (service/security/JwtTokenCustomizer.customize)
     - Không phải access token / ID token → return
     - Grant client_credentials → roles = ["SERVICE"]
     - Ngược lại resolveUser(principal):
         principal là OAuth2User (GitHub) → userService.findById(UUID)
         còn lại (form)                    → userService.findByUsername(name)
       → SELECT app_user + app_user_role (role đọc mới mỗi lần cấp token)
       → ghi đè sub = UUID ; thêm preferred_username, roles (ArrayList, đã sort), name, email, picture

3. NimbusJwtEncoder.encode(header, claims):
     a. Chọn key: JWKSelector(alg=RS256, kty=RSA) → jwkSource → RSAKey từ SigningKeyService
     b. Header được thêm kid = <kid của khóa>
     c. signingInput = BASE64URL(header) + "." + BASE64URL(payload)
     d. RSASSASigner: chữ ký = RSASSA-PKCS1-v1_5( SHA-256(signingInput), RSA private key 2048-bit )
     e. JWT = signingInput + "." + BASE64URL(chữ ký)
```

Ví dụ JWT:

```
Header : {"kid":"3f2c...","alg":"RS256"}
Payload: {"iss":"http://localhost:9000","sub":"8b1c...-uuid","aud":"api-gateway",
          "preferred_username":"octocat","roles":["ADMIN","USER"],"name":"...",
          "scope":["openid","profile","email"],"iat":...,"exp":...,"jti":"..."}
```

**Public key cho bên ngoài**: `GET /oauth2/jwks`, do `NimbusJwkSetEndpointFilter` xử lý, **chỉ trả phần public** (`kty`, `e`, `n`, `kid`). Private key không bao giờ rời auth-service.

> `ArrayList` trong claim `roles` là bắt buộc: claim được lưu vào `oauth2_authorization` bằng Jackson, mà Jackson chỉ deserialize các kiểu collection nằm trong allowlist. `List.of()` hay `toList()` sẽ lỗi khi đọc lại.

## 8. Gateway verify ID token và tạo session

Vẫn ở gateway, trong `OidcAuthorizationCodeReactiveAuthenticationManager`:

1. **Verify ID token**: `ReactiveOidcIdTokenDecoderFactory` tạo `NimbusReactiveJwtDecoder` từ `jwk-set-uri`, gọi `GET http://auth-service:9000/oauth2/jwks` (có cache).
   - Lấy public key theo `kid` và verify chữ ký RS256.
   - `OidcIdTokenValidator` kiểm tra `aud` có chứa `api-gateway`, `exp`/`iat` hợp lệ, và `nonce` khớp với nonce trong Redis (chống replay).
2. **Gọi userinfo**: `OidcReactiveOAuth2UserService` gọi `GET http://auth-service:9000/userinfo` với `Authorization: Bearer <access_token>`.
   - Ở auth-service, chain 1 có `.oauth2ResourceServer(jwt)`, dùng **bean `jwtDecoder` cục bộ** (verify bằng `jwkSource` trong RAM, không đi qua mạng).
   - `OidcUserInfoEndpointFilter` trả claims lấy từ ID token, lọc theo scope.
3. Bean `oidcUserService` của gateway đọc `idToken.getClaimAsStringList("roles")`, thêm `ROLE_USER` / `ROLE_ADMIN`, rồi tạo `DefaultOidcUser` với name attribute là `sub`.
4. Lưu kết quả:
   - `OAuth2AuthenticationToken` (gồm `OidcUser` và ID token) nằm trong SecurityContext, lưu vào **WebSession trên Redis** (namespace `microshop:gateway:session`). Browser nhận cookie `SESSION`, có HttpOnly.
   - `OAuth2AuthorizedClient` (access token và refresh token) lưu trong `ServerOAuth2AuthorizedClientRepository`. Xem lưu ý 1 ở mục 14.
5. 302 về `/`. React gọi `GET /api/me`, được `GatewayController.me()` xử lý: trả `id`, `username`, `name`, `picture`, `roles` và **không trả token** (mô hình BFF).

---

## 9. Gọi API: chuyển token xuống service khác

Ví dụ `POST /api/orders`, browser gửi cookie `SESSION` và header `X-XSRF-TOKEN`. Ở gateway, request đi qua theo thứ tự:

1. **Security WebFilterChain**:
   - Nạp SecurityContext từ Redis.
   - **Kiểm tra CSRF** (`csrfRequiredMatcher`): method không phải GET và không có header Bearer, nên bắt buộc `X-XSRF-TOKEN` phải khớp cookie `XSRF-TOKEN`.
   - `authorizeExchange`: `/api/admin/**` cần `ROLE_ADMIN`, còn lại chỉ cần `authenticated`.
2. **Định tuyến**: `Path=/api/orders/**` khớp route `order-service`.
3. **Default filters**:
   - `RemoveRequestHeader=Cookie`: cookie của browser không lọt xuống service.
   - `SaveSession`.
   - **`TokenRelay`** (`TokenRelayGatewayFilterFactory`):
     - Gọi `ReactiveOAuth2AuthorizedClientManager.authorize("microshop", principal)`.
     - **Token còn hạn** (có trừ clock skew 60 giây) thì dùng luôn.
     - **Hết hạn** thì `RefreshTokenReactiveOAuth2AuthorizedClientProvider` gọi:
       ```
       POST /oauth2/token  grant_type=refresh_token&refresh_token=...  (Basic auth)
       ```
       Ở auth-service, `OAuth2RefreshTokenAuthenticationProvider`:
       - `SELECT ... WHERE refresh_token_value = ?`, kiểm tra còn hạn (8 giờ), chưa bị vô hiệu, đúng client.
       - Chạy lại `JwtGenerator` và **`JwtTokenCustomizer`**. **Đây là lúc role mới trong DB vào token.**
       - `reuseRefreshTokens = false` nên sinh **refresh token mới**, token cũ hết hiệu lực.
       - Sinh ID token mới (vì có scope `openid`).
       - **UPDATE `oauth2_authorization`**.
     - Thêm header `Authorization: Bearer eyJ...`.
   - `RequestRateLimiter`: giới hạn qua Redis theo `userKeyResolver`, 20 request/giây.
4. Filter riêng của route: `CircuitBreaker` (và `Retry` cho GET của product). Sau đó forward tới `http://order-service:8082/api/orders`.

> Postman/curl có thể gọi thẳng gateway bằng `Authorization: Bearer`. Khi đó gateway là resource server (`oauth2ResourceServer` + `bearerTokenConverter()`) và bỏ qua CSRF.

## 10. Service phía sau verify JWT

order-service, product-service và notification-service cấu hình giống nhau:

```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: http://localhost:9000                 # iss phải khớp
  jwk-set-uri: http://auth-service:9000/oauth2/jwks # lấy public key (mạng nội bộ)
  authorities-claim-name: roles
  authority-prefix: ROLE_
```

Chuỗi xử lý trong `SecurityFilterChain` (`oauth2ResourceServer(jwt)`, `STATELESS`, tắt CSRF):

```
BearerTokenAuthenticationFilter
  └ DefaultBearerTokenResolver: lấy chuỗi sau "Bearer "
  └ JwtAuthenticationProvider
      └ NimbusJwtDecoder.decode(token)     (Spring Boot tạo từ jwk-set-uri, kèm JwtIssuerValidator)
          1. Parse 3 phần, đọc header: alg=RS256, kid=...
          2. JWKSource từ xa: lấy key theo kid từ cache; cache trống hoặc gặp kid lạ → GET /oauth2/jwks
          3. RSASSAVerifier: dùng public key (n, e) kiểm tra chữ ký trên BASE64URL(header).BASE64URL(payload)
             → payload bị sửa một bit là chữ ký không khớp → 401
          4. Validators:
               JwtTimestampValidator: exp, nbf (lệch giờ tối đa 60s)
               JwtIssuerValidator   : iss == "http://localhost:9000"
      └ JwtAuthenticationConverter
          claim "roles":["USER"] → GrantedAuthority ROLE_USER ; principal name = claim "sub" (UUID)
      └ JwtAuthenticationToken đưa vào SecurityContext (chỉ sống trong request này)
AuthorizationFilter
  └ /api/cart/**, /api/orders/** cần hasRole("USER") ; /api/admin/** cần hasRole("ADMIN")
Controller
  └ @AuthenticationPrincipal Jwt jwt → jwt.getSubject() = userId
```

**Điểm then chốt**: service phía sau **không gọi auth-service ở mỗi request**. Chỉ lần đầu hoặc khi gặp `kid` lạ nó mới tải JWKS. Mỗi lần verify sau đó là phép toán RSA cục bộ, nên auth-service có tạm chết thì các token còn hạn vẫn dùng được.

API của chính auth-service (`/api/users/me`, `/api/admin/users`, `PUT /api/admin/users/{id}/roles`) đi qua **chain 2**, verify bằng **`jwtDecoder` cục bộ** và dùng `WebSecurityConfig.rolesConverter()`.

## 11. Gọi service với service (client credentials)

order-service cần lấy thông tin sản phẩm từ product-service:

```
ProductClient (HTTP interface) → RestClient
  └ OAuth2ClientHttpRequestInterceptor (registrationId "order-service")
      └ AuthorizedClientServiceOAuth2AuthorizedClientManager
          token còn trong cache InMemory? → dùng lại
          hết hạn/chưa có → POST http://auth-service:9000/oauth2/token
                            grant_type=client_credentials&scope=product.read  (Basic order-service:secret)
```

Ở auth-service, `OAuth2ClientCredentialsAuthenticationProvider`:

- Xác thực secret bằng bcrypt.
- `JwtGenerator` tạo token với `sub = "order-service"`.
- `JwtTokenCustomizer` vào nhánh `CLIENT_CREDENTIALS`, gán `roles = ["SERVICE"]`.
- **INSERT `oauth2_authorization`** với `principal_name = 'order-service'`. Chỉ có access token, không có refresh token.

Sau đó order-service gọi `GET http://product-service:8081/internal/products?ids=...` với header Bearer. product-service verify như mục 10, và `@PreAuthorize("hasRole('SERVICE')")` chỉ cho token dịch vụ đi qua.

## 12. Logout (OIDC RP-initiated)

1. Browser gửi `POST /logout` tới gateway (có CSRF token).
2. Gateway hủy WebSession trên Redis, rồi `OidcLogoutHandler.onLogoutSuccess()` redirect tới:
   ```
   http://localhost:9000/connect/logout?id_token_hint=<ID token>&post_logout_redirect_uri=http://localhost:8080/
   ```
3. Ở auth-service, `OidcLogoutEndpointFilter`:
   - Verify `id_token_hint` bằng `jwtDecoder`.
   - Kiểm tra `post_logout_redirect_uri` đã được đăng ký.
   - Hủy session `MS_AUTH_SESSION`. Nếu không hủy, lần sau user sẽ được đăng nhập ngay mà không phải nhập lại.
   - Redirect về gateway.

---

## 13. Tổng hợp thao tác DB và nơi lưu trạng thái

| Thời điểm | Bảng / nơi lưu | Thao tác |
|---|---|---|
| Khởi động lần đầu | `signing_key` | INSERT cặp khóa RSA |
| Khởi động lần đầu | `oauth2_registered_client` | INSERT `api-gateway`, `order-service` |
| Khởi động lần đầu | `app_user`, `app_user_role` | INSERT `user`, `admin` |
| Login GitHub | `app_user`, `app_user_role` | INSERT ở lần đầu, các lần sau UPDATE profile và `last_login_at` |
| Login form | `app_user` | Chỉ SELECT |
| `/oauth2/authorize` | `oauth2_authorization` | INSERT (code, principal, request PKCE) |
| `/oauth2/token` (code) | `oauth2_authorization` | UPDATE (access, refresh, id token; đánh dấu code đã dùng) |
| Lúc ký token | `app_user`, `app_user_role` | SELECT role mới nhất |
| Refresh | `oauth2_authorization` | SELECT theo refresh token, UPDATE token mới |
| Client credentials | `oauth2_authorization` | INSERT |
| `/userinfo` | `oauth2_authorization` | SELECT theo access token |
| Session login của auth-service | RAM Tomcat | Không lưu DB, restart auth-service là mất |
| Session của gateway | Redis | SecurityContext, OAuth2AuthorizationRequest, CSRF |

## 14. Lưu ý và hạn chế hiện tại

1. **Token ở gateway có thể không nằm trong Redis như comment nói.** Gateway không khai báo bean `ServerOAuth2AuthorizedClientRepository` nào. Theo autoconfig mặc định của Spring Boot, `OAuth2AuthorizedClient` (access và refresh token) nằm trong `InMemoryReactiveOAuth2AuthorizedClientService`, tức **RAM của gateway**; chỉ SecurityContext nằm trong Redis. Hệ quả: restart gateway hoặc chạy nhiều instance thì `TokenRelay` mất token. Có thể sửa bằng cách khai báo `WebSessionServerOAuth2AuthorizedClientRepository`. Cần chạy thử để xác nhận.
2. **Service phía sau không kiểm tra `aud`.** Mọi JWT do auth-service ký, kể cả token `SERVICE`, đều được chấp nhận, rồi chỉ phân biệt bằng `roles`.
3. **Role trong session gateway không cập nhật.** Authorities của gateway lấy từ ID token **lúc login**. Admin đổi role thì service phía sau thấy role mới sau lần refresh (tối đa khoảng 5 phút), nhưng rule `/api/admin/**` ở gateway vẫn dùng role cũ cho tới khi đăng nhập lại.
4. **JWT không thu hồi được tức thì.** Đổi role hoặc khóa user thì token cũ vẫn có hiệu lực tới khi hết hạn (5 phút).
5. **Cờ `enabled` chưa được kiểm tra đủ chỗ.** `LocalUserDetailsService` có kiểm tra. `UserServiceImpl.loginWithGithub` và `JwtTokenCustomizer` thì không, nên user GitHub bị disable vẫn đăng nhập được, và refresh token vẫn dùng được.
6. **Không chặn gỡ admin cuối cùng** trong `PUT /api/admin/users/{id}/roles`.
7. **Khóa ký và token lưu thô trong DB.** Chưa có key rotation, private key lưu Base64 trong `signing_key`, token lưu dạng TEXT trong `oauth2_authorization`. Production nên dùng KMS hoặc Vault.
8. **Giá trị mặc định chỉ để học**: `gateway-secret`, `order-service-secret`, `DEMO_USERS_ENABLED=true` (`admin/admin`). Khi deploy thật phải đặt lại qua biến môi trường.
