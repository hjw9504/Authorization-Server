# Authorization-Server

Spring Boot 3.3.3와 Spring Authorization Server로 구현한 OAuth 2.0 / OpenID Connect 인증 서버입니다. 브라우저 폼 로그인 시 MySQL의 `member` 테이블에서 사용자를 조회하고, 등록된 클라이언트에 Authorization Code 방식으로 토큰을 발급합니다.

## 로컬 실행

1. JDK 21과 MySQL을 준비합니다. 기본 DB 주소는 `localhost:3306/TEST`입니다. 로그인하려면 [MemberVo](src/main/java/com/project/authorization_server/entity/MemberVo.java)에 맞는 `member` 테이블과 사용자 레코드가 필요합니다. 현재 로그인 구현은 `user_id`로 조회하고 입력한 비밀번호의 SHA-256 소문자 16진수 해시를 `user_pw`와 비교합니다.
2. DB 접속 정보를 환경 변수 `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`로 지정합니다. 기본 포트와 연결 설정은 [application.properties](src/main/resources/application.properties)에 있습니다.
3. 프로젝트 루트에서 실행합니다. 새로 클론한 저장소에는 Wrapper JAR가 빠져 있으므로 설치된 Gradle 8.8로 `gradle bootRun`을 실행합니다. 로컬에 Wrapper JAR가 있으면 `./gradlew bootRun`을 사용할 수 있습니다.

기본 서버 주소는 `http://localhost:8081`입니다. 다음 요청으로 OIDC 메타데이터와 서버가 제공하는 엔드포인트를 확인할 수 있습니다.

```sh
curl -fsS http://localhost:8081/.well-known/openid-configuration
```

## OAuth 클라이언트

| 항목 | 로컬 설정 |
| --- | --- |
| 클라이언트 ID | `spring-oauth2` |
| 클라이언트 인증 | `client_secret_basic` |
| Grant | `authorization_code`, `refresh_token` |
| 리디렉션 URI | `http://localhost:8080/oauth/callback/oauth2` |
| 로그아웃 후 URI | `http://localhost:8080/` |
| Scope | `openid`, `profile` |
| 인가 / 토큰 엔드포인트 | `/oauth2/authorize`, `/oauth2/token` |
| 액세스 토큰 유효기간 | 1시간 |

인가 요청 시 사용자는 `/login`에서 로그인하고 요청된 권한에 동의합니다. 포트 8080의 콜백은 클라이언트 애플리케이션에서 처리합니다. 등록 클라이언트는 코드에 정의되어 메모리에 저장됩니다.

## API 스펙

### 회원 토큰 API

기본 주소는 `http://localhost:8081`입니다. 아래 네 경로는 로그인 세션 없이 호출할 수 있습니다. 회원 토큰을 발급하려면 Redis와 MySQL의 `service_secure` 테이블에 등록된 `service_id = 'auth'` RSA 키 쌍이 필요합니다.

| 메서드와 경로 | 요청 | 성공 시 `resultData` |
| --- | --- | --- |
| `POST /user/login` | JSON 본문에 문자열 `userId`, `userPw` | `memberId`, `accessToken`, `refreshToken` |
| `POST /token/verify` | `Authorization: Bearer <accessToken>` 헤더, 본문 없음 | 문자열 `"success"` |
| `POST /token/refresh` | `X-Refresh-Token: <refreshToken>` 헤더와 JSON 본문 `{"memberId":"..."}` | 같은 회원의 새 토큰 쌍과 `memberId` |
| `GET /token/public-key` | 헤더와 본문 불필요 | `{"publicKey":"..."}` (Base64 인코딩된 X.509 형식 RSA 공개키) |

**로그인 요청**

```sh
curl -sS http://localhost:8081/user/login \
  -H 'Content-Type: application/json' \
  -d '{"userId":"demo","userPw":"example-password"}'
```

**로그인 성공 응답 예시** (HTTP 200, 토큰 값 생략)

```json
{
  "resultData": {
    "memberId": "member-123",
    "accessToken": "<access-token>",
    "refreshToken": "<refresh-token>"
  },
  "status": "OK",
  "errorCode": 0
}
```

**검증과 재발급** 예시에서 환경 변수는 로그인 응답의 같은 이름 필드에 해당합니다. 재발급 본문의 `memberId`에는 응답으로 받은 회원 식별자를 넣습니다.

```sh
curl -sS -X POST http://localhost:8081/token/verify \
  -H "Authorization: Bearer ${ACCESS_TOKEN}"

curl -sS http://localhost:8081/token/refresh \
  -H 'Content-Type: application/json' \
  -H "X-Refresh-Token: ${REFRESH_TOKEN}" \
  -d '{"memberId":"member-123"}'
```

액세스 토큰은 RS512로 서명하며 유효기간은 1시간입니다. `sub`는 `memberId`, `iss`는 `jungs.com`입니다. 검증 시 서명과 만료 시간 외에 Redis에 등록된 회원별 최근 액세스 토큰 5개에 포함되는지도 확인합니다. 리프레시 토큰은 7일간 유효하며 재발급에 성공하면 사용한 토큰이 소진됩니다. 클라이언트는 응답의 새 토큰 두 개를 저장해야 합니다.

| HTTP 상태 | 발생 조건 예시 |
| --- | --- |
| `400 Bad Request` | 필수 JSON 본문 또는 `X-Refresh-Token` 헤더 누락 |
| `401 Unauthorized` | 로그인 정보 불일치, 유효하지 않은 액세스 토큰, 리프레시 토큰 만료·재사용·회원 불일치 |
| `415 Unsupported Media Type` | 로그인 또는 재발급 요청에 JSON 이외의 본문 형식 사용 |

### 브라우저 페이지와 세션

| 메서드와 경로 | 접근 조건 및 동작 |
| --- | --- |
| `GET /login` | 로그인 폼 표시 |
| `POST /login` | 폼의 `username`, `password`, CSRF 토큰 제출. 성공하면 회원 토큰을 세션에 저장하고 원래 요청한 페이지 또는 홈으로 이동 |
| `GET /` | 로그인 필요. `Accept: text/html`이면 회원 토큰 페이지, `Accept: text/plain`이면 `Hello` |
| `GET /init` | 로그인 필요. `Init` 반환 |
| `GET /admin` | 세션에 `ROLE_ADMIN` 권한 필요. 성공 시 `Admin`, 일반 회원은 HTTP 403 |
| `POST /logout` | 페이지의 CSRF 토큰이 포함된 폼으로 세션 로그아웃 |

### OAuth 2.0 / OIDC 엔드포인트

등록 클라이언트는 위의 **OAuth 클라이언트** 설정을 사용합니다. 이 흐름의 토큰 응답에는 표준 OAuth 필드인 `access_token`, `token_type`, `expires_in` 등이 들어갑니다.

| 메서드와 경로 | 요청 및 용도 |
| --- | --- |
| `GET /.well-known/openid-configuration` | 인증 없이 OIDC 설정과 엔드포인트 주소 조회 |
| `GET /oauth2/authorize` | 브라우저에서 `response_type=code`, `client_id`, 등록된 `redirect_uri`, `scope`, `state`를 전달. 로그인 및 동의 후 콜백으로 인가 코드 전달 |
| `POST /oauth2/token` | HTTP Basic 클라이언트 인증과 폼 본문 사용. 코드 교환 시 `grant_type=authorization_code`, `code`, `redirect_uri`를, 갱신 시 `grant_type=refresh_token`, `refresh_token`을 전달 |
| `POST /oauth2/introspect` | 클라이언트 인증과 폼 필드 `token`을 전달하여 OAuth 토큰의 `active` 상태 조회 |

## 빌드와 테스트

```sh
gradle test bootJar
```

실행 가능한 JAR는 `build/libs/`에 생성됩니다. 현재 자동 테스트는 Spring 애플리케이션 컨텍스트 로딩을 확인합니다. 로그인, 사용자 권한, 토큰 발급은 별도 검증이 필요합니다.
