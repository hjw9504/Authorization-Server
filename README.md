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

## 빌드와 테스트

```sh
gradle test bootJar
```

실행 가능한 JAR는 `build/libs/`에 생성됩니다. 현재 자동 테스트는 Spring 애플리케이션 컨텍스트 로딩을 확인합니다. 로그인, 사용자 권한, 토큰 발급은 별도 검증이 필요합니다.

## DB 연동 이후 우선 작업

로컬 MySQL 연동을 확인했습니다. 다음 작업은 로그인 결과에 회원별 권한이 정확히 반영되는지 검증하는 것입니다.

1. **권한 매핑 수정** — 현재 로그인은 모든 회원에 대해 `getGrantedAuthorities("USER")`를 호출합니다. 이 메서드의 `switch`가 다음 분기까지 실행되어 일반 회원에게도 `ROLE_ADMIN`이 부여됩니다. [AuthUserService](src/main/java/com/project/authorization_server/service/AuthUserService.java)에서 `member.role`을 기준으로 권한을 구성하고, [SecureConfig](src/main/java/com/project/authorization_server/config/SecureConfig.java)에서 해당 권한을 그대로 사용하도록 수정합니다.
2. **폼 로그인 회귀 테스트 추가** — 일반 회원이 올바른 비밀번호로 로그인하면 권한 목록에 `ROLE_USER` 하나만 있는지 검증합니다. 잘못된 비밀번호를 입력하거나 존재하지 않는 아이디를 사용하면 인증이 실패하는지도 확인합니다.
3. **비밀번호 검증 통합** — 현재 폼 로그인은 해시를 직접 비교하고 [PasswordUtil](src/main/java/com/project/authorization_server/config/PasswordUtil.java)의 `matches()`는 항상 `false`를 반환합니다. 기존 SHA-256 계정의 로그인을 테스트로 보장한 뒤 검증을 `matches()`로 통합하고, 인증 성공 시 적응형 비밀번호 해시로 전환합니다.

## 운영 전 확인할 사항

- JWT 서명 키가 시작할 때마다 바뀝니다. 재시작 후에도 기존 토큰을 검증하려면 서명 키를 영속화해야 합니다.
- DB 자격 증명과 OAuth 클라이언트 시크릿이 소스에 설정되어 있습니다. 운영 배포 전에는 값을 교체하고 외부에서 주입해야 합니다.
