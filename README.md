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

## 운영 전 확인할 사항

- 현재 권한 매핑의 `switch`에서 일반 사용자에게도 `ROLE_ADMIN`이 추가됩니다. 역할 기반 접근 제어를 적용하기 전에 매핑을 수정해야 합니다.
- JWT 서명 키가 시작할 때마다 바뀝니다. 재시작 후에도 기존 토큰을 검증하려면 서명 키를 영속화해야 합니다.
- DB 자격 증명과 OAuth 클라이언트 시크릿이 소스에 설정되어 있습니다. 운영 배포 전에는 값을 교체하고 외부에서 주입해야 합니다. 사용자 비밀번호는 기존 SHA-256 해시에서 적응형 비밀번호 해시로 전환할 필요가 있습니다.
