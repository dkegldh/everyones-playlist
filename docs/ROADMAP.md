# ROADMAP

> 콘텐츠 평가·큐레이션 및 실시간 같이 보기 서비스 백엔드 개발 로드맵
> ⚠️ 필드명은 추정값입니다. 제공된 API 명세(`NotificationDto`, `DirectMessageDto` 등)와 대조해 맞춰 주세요.

## 목차

1. [기술 스택](#1-기술-스택)
2. [ERD](#2-erd)
3. [단계별 작업](#3-단계별-작업)
4. [진행 순서 및 병렬화](#4-진행-순서-및-병렬화)

---

## 1. 기술 스택

| 구분 | 사용 기술 |
| --- | --- |
| Framework | Spring Boot 3, Spring Security, Spring Data JPA |
| DB | PostgreSQL, Flyway |
| Cache / 세션 | Redis (임시 비밀번호 TTL, JWT 세션, 시청 세션) |
| 인증 | JWT (Access Token + Refresh Token), OAuth2 Client (Google, Kakao) |
| 배치 | Spring Batch + `@Scheduled` |
| 실시간 | WebSocket (STOMP), Server Sent Event |
| 외부 API | TMDB API, TheSportsDB API |
| 문서화 | Springdoc (Swagger) |
| 인프라 | Docker, docker-compose, AWS |

---

## 2. ERD

```mermaid
erDiagram
    users {
        UUID id PK
        varchar email UK
        varchar password "소셜 전용 계정은 null 가능"
        varchar name
        varchar profile_image_url
        varchar role "ADMIN | USER"
        boolean locked
        varchar temp_password "임시 비밀번호(해시)"
        timestamp temp_password_expires_at "발급 후 3분"
        timestamp created_at
        timestamp updated_at
    }
    jwt_sessions {
        UUID id PK
        UUID user_id FK
        text access_token
        text refresh_token UK
        timestamp expires_at
        timestamp created_at
    }
    social_accounts {
        UUID id PK
        UUID user_id FK
        varchar provider "GOOGLE | KAKAO"
        varchar provider_user_id "UK(provider, provider_user_id)"
        timestamp created_at
    }
    contents {
        UUID id PK
        varchar type "MOVIE | TV_SERIES | SPORT"
        varchar title
        text description
        varchar thumbnail_url
        varchar source "TMDB | SPORTS_DB | ADMIN"
        varchar external_id "UK(source, external_id)"
        double average_rating
        int review_count
        timestamp created_at
        timestamp updated_at
    }
    tags {
        UUID id PK
        varchar name UK
    }
    content_tags {
        UUID content_id PK, FK
        UUID tag_id PK, FK
    }
    reviews {
        UUID id PK
        UUID content_id FK
        UUID author_id FK
        text text
        double rating
        timestamp created_at
        timestamp updated_at
    }
    playlists {
        UUID id PK
        UUID owner_id FK
        varchar title
        text description
        int subscriber_count
        timestamp created_at
        timestamp updated_at
    }
    playlist_contents {
        UUID id PK
        UUID playlist_id FK
        UUID content_id FK
        timestamp created_at
    }
    subscriptions {
        UUID id PK
        UUID playlist_id FK
        UUID subscriber_id FK
        timestamp created_at
    }
    follows {
        UUID id PK
        UUID follower_id FK
        UUID followee_id FK
        timestamp created_at
    }
    conversations {
        UUID id PK
        timestamp created_at
        timestamp updated_at
    }
    conversation_participants {
        UUID conversation_id PK, FK
        UUID user_id PK, FK
        timestamp last_read_at
    }
    direct_messages {
        UUID id PK
        UUID conversation_id FK
        UUID sender_id FK
        text content
        timestamp created_at
    }
    notifications {
        UUID id PK
        UUID receiver_id FK
        varchar title
        text content
        varchar level "INFO | WARNING | ERROR"
        boolean is_read
        timestamp created_at
    }
    watching_sessions {
        UUID id PK
        UUID watcher_id FK, UK "1인 1세션"
        UUID content_id FK
        timestamp created_at
    }

    users ||--o{ jwt_sessions : has
    users ||--o{ social_accounts : links
    users ||--o{ reviews : writes
    users ||--o{ playlists : owns
    users ||--o{ subscriptions : subscribes
    users ||--o{ follows : "follower"
    users ||--o{ follows : "followee"
    users ||--o{ conversation_participants : joins
    users ||--o{ direct_messages : sends
    users ||--o{ notifications : receives
    users ||--o| watching_sessions : watches
    contents ||--o{ content_tags : ""
    tags ||--o{ content_tags : ""
    contents ||--o{ reviews : ""
    contents ||--o{ playlist_contents : ""
    playlists ||--o{ playlist_contents : ""
    playlists ||--o{ subscriptions : ""
    conversations ||--o{ conversation_participants : ""
    conversations ||--o{ direct_messages : ""
    contents ||--o{ watching_sessions : ""
```

### 설계 노트

- **채팅 메시지**: DB에 저장하지 않으므로 테이블이 없습니다. STOMP로만 전달합니다.
- **`watching_sessions`**: DB 또는 Redis로 관리합니다. 단일 서버라면 메모리 Map으로도 충분하지만, 프로필에서 "현재 시청 중인 콘텐츠"를 조회해야 하므로 확장성을 고려하면 Redis를 권장합니다.
- **`jwt_sessions`**: 강제 로그아웃 처리용입니다. 권한 변경·계정 잠금·재로그인 시 해당 사용자의 세션을 무효화합니다.
- **임시 비밀번호**: `users` 컬럼 대신 Redis TTL(3분)로 관리해도 됩니다. 비밀번호 재설정 시 즉시 삭제합니다.
- **유니크 제약**
  - `reviews(content_id, author_id)`
  - `subscriptions(playlist_id, subscriber_id)`
  - `follows(follower_id, followee_id)`
  - `playlist_contents(playlist_id, content_id)`
- **반정규화 컬럼**: `average_rating`, `review_count`, `subscriber_count`는 목록 정렬·조회 성능용이므로 리뷰·구독 변경 시 함께 갱신해야 합니다.
- **Spring Batch 메타 테이블(`BATCH_*`)**: `spring.batch.jdbc.initialize-schema` 또는 Flyway 스크립트로 별도 생성합니다.

---

## 3. 단계별 작업

### Step 0. 프로젝트 기반

- [ ] Spring Boot 3, JPA, PostgreSQL, Flyway 설정
- [ ] docker-compose 구성 (PostgreSQL, Redis)
- [x] `BaseEntity` (id, createdAt, updatedAt) 작성
- [x] 전역 예외 처리 (`ErrorCode`, `ErrorResponse`, `@RestControllerAdvice`)
- [ ] Swagger 설정
- [ ] 커서 기반 페이지네이션 공통 DTO
- [ ] 제공된 프론트엔드 정적 파일 서빙 확인

### Step 1. 회원 · 인증/인가 ⭐ 핵심

- [ ] 회원 가입 (이메일 중복 검사, BCrypt 암호화)
- [ ] Spring Security 기본 설정
- [ ] CSRF: `CookieCsrfTokenRepository` 사용 (쿠키 `XSRF-TOKEN`, 헤더 `X-XSRF-TOKEN`)
- [ ] JWT 로그인
  - [ ] Access Token: 응답 바디로 전달
  - [ ] Refresh Token: HttpOnly 쿠키로 전달
  - [ ] 토큰 재발급 API
  - [ ] 로그아웃 API
- [ ] `JwtRegistry`(jwt_sessions): 로그인 시 기존 세션 무효화 → 강제 로그아웃
  - [ ] 프로토타입용 동시 로그인 허용 설정 플래그
- [ ] 서버 시작 시 어드민 계정 초기화 (`ApplicationRunner`)
- [ ] 어드민 기능
  - [ ] 사용자 목록 조회
  - [ ] 권한 변경 (`ADMIN` / `USER`) → 해당 사용자 세션 무효화
  - [ ] 계정 잠금 → 세션 무효화 + 로그인 차단
- [ ] 비밀번호 초기화
  - [ ] 임시 비밀번호 발급 (`temporary1!!` 고정, 3분 만료)
  - [ ] 로그인 시 일반 비밀번호와 임시 비밀번호를 함께 검사
  - [ ] 비밀번호 재설정 시 임시 비밀번호 파기

### Step 2. 콘텐츠 관리

- [ ] 관리자 전용 콘텐츠 CRUD
  - [ ] 썸네일 업로드 (로컬 → 추후 S3)
  - [ ] 태그 연결
- [ ] 콘텐츠 목록·검색 (타입·태그·키워드 필터, 정렬, 커서 페이지네이션)
- [ ] Spring Batch 수집 Job
  - [ ] TMDB: 영화, TV 시리즈
  - [ ] TheSportsDB: 스포츠 경기
  - [ ] Reader(API 호출) → Processor(변환·중복 검사) → Writer
  - [ ] `source` + `external_id` 기준 upsert
  - [ ] 재시도·스킵 정책
  - [ ] `@Scheduled` 주기 실행 (+ 수동 실행 API)

### Step 3. 리뷰 · 평점

- [ ] 리뷰 CRUD (본인만 수정·삭제)
- [ ] 리뷰 변경 시 `average_rating`, `review_count` 갱신

### Step 4. 플레이리스트 · 구독

- [ ] 플레이리스트 CRUD
- [ ] 플레이리스트에 콘텐츠 추가·삭제
- [ ] 구독 / 구독 취소, `subscriber_count` 갱신
- [ ] 알림 이벤트 발행
  - [ ] 내 플레이리스트를 구독
  - [ ] 구독 중인 플레이리스트에 콘텐츠 추가

### Step 5. 프로필 · 팔로우

- [ ] 프로필 조회 (보유·구독 플레이리스트 포함)
- [ ] 본인 프로필 수정 (이름, 프로필 사진)
- [ ] 팔로우 / 언팔로우, 팔로워·팔로잉 수 조회
- [ ] 알림 이벤트 발행
  - [ ] 다른 사용자가 나를 팔로우
  - [ ] 팔로우한 사용자의 플레이리스트 신규 등록

### Step 6. 알림 · SSE

- [ ] `/api/sse` 엔드포인트
  - [ ] `SseEmitter` 저장소
  - [ ] 연결 직후 더미 이벤트 전송 (503 방지)
  - [ ] 주기적 heartbeat
  - [ ] `Last-Event-ID` 기반 유실 이벤트 재전송
- [ ] 알림 저장, 목록 조회, 읽음 처리, 삭제 API
- [ ] `@TransactionalEventListener(AFTER_COMMIT)` + `@Async`로 이벤트 수신 → 알림 저장 → SSE 전송 (이벤트 이름 `notifications`)
- [ ] 권한 변경 알림 연결

### Step 7. WebSocket · 실시간 같이 보기

- [ ] STOMP 설정 (엔드포인트 `/ws`, 구독 prefix `/sub`, 발행 prefix `/pub`)
- [ ] `ChannelInterceptor`: CONNECT 프레임의 Authorization 헤더로 JWT 검증 → Principal 설정
- [ ] Spring Security 메시지 보안 적용
- [ ] 시청 세션
  - [ ] `SUBSCRIBE /sub/contents/{contentId}/watch` 시 입장, 연결 해제 시 퇴장
  - [ ] `WatchingSessionChange` 브로드캐스트
  - [ ] 팔로워에게 "실시간 콘텐츠 시청" 알림
- [ ] 콘텐츠 채팅
  - [ ] `SEND /pub/contents/{contentId}/chat` (`ContentChatSendRequest`)
  - [ ] `SUBSCRIBE /sub/contents/{contentId}/chat` (`ContentChatDto`)
  - [ ] DB 저장 없음
- [ ] 프로필용 사용자 현재 시청 콘텐츠 조회 API

### Step 8. DM

- [ ] 대화방 생성 (두 사용자 간 1개만 존재)
- [ ] 대화방 목록·메시지 커서 조회, 읽음 처리
- [ ] `SEND /pub/conversations/{conversationId}/direct-messages` (`DirectMessageSendRequest`) → 저장
- [ ] `SUBSCRIBE /sub/conversations/{conversationId}/direct-messages` (`DirectMessageDto`)
- [ ] 비활성 대화방 수신자에게 SSE 이벤트 전송 (이벤트 이름 `direct-messages`)
- [ ] DM 수신 알림

### Step 9. 소셜 계정 연동 (심화)

- [ ] `spring-security-oauth2-client` 설정 (Google, Kakao)
- [ ] 커스텀 `OAuth2UserService`
  - [ ] Kakao: `{닉네임}_{회원ID}@kakao.com` 가상 이메일 사용
  - [ ] 기존 계정 연결 또는 신규 생성
- [ ] 성공 핸들러: JWT 발급 후 프론트로 리다이렉트
- [ ] 실패 핸들러: `/#/sign-in?error=oauth_failed&error_message=...`로 리다이렉트

### Step 10. 마무리 · 고도화

- [ ] 단위·통합 테스트 (인증 필터, 배치, WebSocket)
- [ ] 다중 서버 대비
  - [ ] SSE·WebSocket 메시지: Redis Pub/Sub 또는 외부 브로커
  - [ ] JwtRegistry·시청 세션: Redis 이전
- [ ] 배포 (Docker, AWS)
- [ ] 로깅·모니터링 (Actuator)

---

## 4. 진행 순서 및 병렬화

```mermaid
flowchart LR
    S0[Step 0<br/>기반] --> S1[Step 1<br/>회원·인증]
    S1 --> S2[Step 2<br/>콘텐츠]
    S2 --> S3[Step 3<br/>리뷰]
    S1 --> S4[Step 4<br/>플레이리스트]
    S1 --> S5[Step 5<br/>프로필·팔로우]
    S4 --> S6[Step 6<br/>알림·SSE]
    S5 --> S6
    S6 --> S7[Step 7<br/>WebSocket]
    S7 --> S8[Step 8<br/>DM]
    S1 --> S9[Step 9<br/>소셜 로그인]
    S3 --> S10[Step 10<br/>마무리]
    S8 --> S10
    S9 --> S10
```

- 알림(Step 6)은 이벤트를 발행하는 쪽(Step 4·5)이 먼저 있어야 붙이기 쉽습니다.
- WebSocket 인증(Step 7)은 Step 1의 JWT 검증 로직을 재사용합니다.
- 팀 작업이라면 Step 1 완료 후 **[Step 2·3]** / **[Step 4·5]** / **[Step 9]**를 병렬로 나눠 진행하세요.
