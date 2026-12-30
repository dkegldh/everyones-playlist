package com.jin.everyonesplaylist.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.jin.everyonesplaylist.TestcontainersConfiguration;
import com.jin.everyonesplaylist.domain.auth.repository.JwtSessionRepository;
import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import com.jin.everyonesplaylist.global.security.jwt.JwtProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 세션 등록·무효화와 동시 재발급을 실제 PostgreSQL의 잠금으로 검증한다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class JwtRegistryTest {

  @Autowired
  private JwtRegistry jwtRegistry;

  @Autowired
  private JwtSessionRepository jwtSessionRepository;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private JwtProperties jwtProperties;

  @Autowired
  private TransactionTemplate transactionTemplate;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  private UUID userId;

  @BeforeEach
  void setUp() {
    userId = saveUser("hong@example.com");
  }

  @AfterEach
  void tearDown() {
    userRepository.deleteAll();
  }

  @Test
  @DisplayName("새 세션을 등록하면 같은 사용자의 기존 세션만 무효화한다")
  void register_invalidatesOnlyOwnSessions() {
    UUID otherSession = jwtRegistry.register(saveUser("kim@example.com"), "other");
    UUID first = jwtRegistry.register(userId, "first");

    UUID second = jwtRegistry.register(userId, "second");

    assertThat(jwtRegistry.isActive(first)).isFalse();
    assertThat(jwtRegistry.isActive(second)).isTrue();
    assertThat(jwtRegistry.isActive(otherSession)).isTrue();
  }

  @Test
  @DisplayName("동시 로그인을 허용하면 기존 세션을 유지한다")
  void register_allowConcurrentLogin() {
    JwtRegistry concurrentRegistry = new JwtRegistry(jwtSessionRepository, userRepository,
        new JwtProperties(jwtProperties.secret(), jwtProperties.accessTokenExpiration(),
            jwtProperties.refreshTokenExpiration(), true));

    // 직접 생성한 객체에는 @Transactional이 적용되지 않아 트랜잭션을 직접 연다
    UUID first = transactionTemplate.execute(tx -> concurrentRegistry.register(userId, "first"));
    UUID second = transactionTemplate.execute(tx -> concurrentRegistry.register(userId, "second"));

    assertThat(jwtRegistry.isActive(first)).isTrue();
    assertThat(jwtRegistry.isActive(second)).isTrue();
  }

  @Test
  @DisplayName("Refresh Token은 원문이 아닌 SHA-256 해시로 저장한다")
  void register_storesHash() {
    jwtRegistry.register(userId, "refresh-token");

    String stored = jdbcTemplate.queryForObject(
        "SELECT refresh_token_hash FROM jwt_sessions", String.class);
    assertThat(stored).matches("[0-9a-f]{64}");
  }

  @Test
  @DisplayName("만료된 세션은 활성 상태가 아니다")
  void isActive_expired() {
    UUID sessionId = jwtRegistry.register(userId, "refresh-token");
    jdbcTemplate.update("UPDATE jwt_sessions SET expires_at = now() - interval '1 minute'");

    assertThat(jwtRegistry.isActive(sessionId)).isFalse();
  }

  @Test
  @DisplayName("같은 Refresh Token으로 동시에 재발급하면 하나만 성공한다")
  void rotate_concurrently() throws Exception {
    int requests = 8;
    jwtRegistry.register(userId, "refresh-token");
    ExecutorService executor = Executors.newFixedThreadPool(requests);
    CountDownLatch start = new CountDownLatch(1);

    try {
      List<Future<Boolean>> results = new ArrayList<>();
      for (int i = 0; i < requests; i++) {
        String newToken = "new-token-" + i;
        results.add(executor.submit(() -> {
          start.await();
          return jwtRegistry.rotate("refresh-token", newToken).isPresent();
        }));
      }
      start.countDown();

      int succeeded = 0;
      for (Future<Boolean> result : results) {
        if(result.get(10, TimeUnit.SECONDS)) {
          succeeded++;
        }
      }
      assertThat(succeeded).isEqualTo(1);
    } finally {
      executor.shutdownNow();
    }
  }

  private UUID saveUser(String email) {
    return userRepository.save(User.createUser("홍길동", email, "encoded")).getId();
  }
}
