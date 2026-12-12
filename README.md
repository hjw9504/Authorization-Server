# Authorization-Server

Spring Boot 3.3.3와 Spring Authorization Server로 구현한 OAuth 2.0 / OpenID Connect 인증 서버입니다. 브라우저 폼 로그인 시 MySQL의 `member` 테이블에서 사용자를 조회하고, 등록된 클라이언트에 Authorization Code 방식으로 토큰을 발급합니다.

## 로컬 실행

1. JDK 21과 MySQL을 준비합니다. 기본 DB 주소는 `localhost:3306/TEST`입니다. 로그인하려면 [MemberVo](src/main/java/com/project/authorization_server/entity/MemberVo.java)에 맞는 `member` 테이블과 사용자 레코드가 필요합니다. 현재 로그인 구현은 `user_id`로 조회하고 입력한 비밀번호의 SHA-256 소문자 16진수 해시를 `user_pw`와 비교합니다.
2. DB 접속 정보를 환경 변수 `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`로 지정합니다. 기본 포트와 연결 설정은 [application.properties](src/main/resources/application.properties)에 있습니다.
3. 프로젝트 루트에서 실행합니다. 새로 클론한 저장소에는 Wrapper JAR가 빠져 있으므로 설치된 Gradle 8.8로 `gradle bootRun`을 실행합니다. 로컬에 Wrapper JAR가 있으면 `./gradlew bootRun`을 사용할 수 있습니다.

기본 서버 주소는 `http://localhost:8081`입니다. Postman의 **Import**에 각 cURL 코드 블록을 하나씩 붙여넣어 요청을 가져옵니다. 다음 요청으로 OIDC 메타데이터와 서버가 제공하는 엔드포인트를 확인할 수 있습니다.

```sh
curl --request GET 'http://localhost:8081/.well-known/openid-configuration'
```

## OAuth 클라이언트

| 항목 | 로컬 설정 |
| --- | --- |
| 클라이언트 ID | `spring-oauth2` |
| 클라이언트 인증 | `client_secret_basic`, `client_secret_post` |
| Grant | `authorization_code`, `refresh_token` |
| 리디렉션 URI | `http://localhost:8080/oauth/callback/oauth2` |
| 로그아웃 후 URI | `http://localhost:8080/` |
| Scope | `openid`, `profile` |
| 인가 / 토큰 엔드포인트 | `/oauth2/authorize`, `/oauth2/token` |
| 액세스 토큰 유효기간 | 1시간 |

인가 요청 시 사용자는 `/login`에서 로그인하고 요청된 권한에 동의합니다. 포트 8080의 콜백은 클라이언트 애플리케이션에서 처리합니다. 등록 클라이언트는 코드에 정의되어 메모리에 저장됩니다.

## API 스펙

### 액세스 토큰 검증

`POST /token/verify`는 인가 저장소에서 활성 액세스 토큰을 확인합니다. Postman 환경의 `accessToken`에 `/oauth2/token` 응답의 `access_token` 값을 저장합니다.

```sh
curl --request POST 'http://localhost:8081/token/verify' \
  --header 'Authorization: Bearer {{accessToken}}'
```

성공하면 HTTP 200과 `{"resultData":"success","status":"OK","errorCode":0}`을 반환합니다. 잘못된 토큰은 HTTP 401을 반환합니다. 현재 인가 저장소는 메모리에 있으므로 서버 재시작 후에는 새 토큰을 발급받아야 합니다.

### OAuth 2.0 / OIDC 엔드포인트

등록 클라이언트는 위의 **OAuth 클라이언트** 설정을 사용합니다. 이 흐름의 토큰 응답에는 표준 OAuth 필드인 `access_token`, `token_type`, `expires_in` 등이 들어갑니다.

| 메서드와 경로 | 요청 및 용도 |
| --- | --- |
| `GET /.well-known/openid-configuration` | 인증 없이 OIDC 설정과 엔드포인트 주소 조회 |
| `GET /oauth2/authorize` | 브라우저에서 `response_type=code`, `client_id`, 등록된 `redirect_uri`, `scope`, `state`를 전달. 로그인 및 동의 후 콜백으로 인가 코드 전달 |
| `POST /oauth2/token` | HTTP Basic 또는 폼 본문의 `client_id`, `client_secret`으로 클라이언트 인증. 코드 교환 시 `grant_type=authorization_code`, `code`, `redirect_uri`를, 갱신 시 `grant_type=refresh_token`, `refresh_token`을 전달 |
| `POST /oauth2/introspect` | 클라이언트 인증과 폼 필드 `token`을 전달하여 OAuth 토큰의 `active` 상태 조회 |

## 빌드와 테스트

```sh
gradle test bootJar
```

실행 가능한 JAR는 `build/libs/`에 생성됩니다.
