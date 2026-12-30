package com.jin.everyonesplaylist.domain.auth.entity;

import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "jwt_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JwtSession extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, unique = true, length = 64)
  private String refreshTokenHash;

  @Column(nullable = false)
  private Instant expiresAt;

  private JwtSession(User user, String refreshTokenHash, Instant expiresAt) {
    this.user = user;
    this.refreshTokenHash = refreshTokenHash;
    this.expiresAt = expiresAt;
  }

  public static JwtSession create(User user, String refreshTokenHash, Instant expiresAt) {
    return new JwtSession(user, refreshTokenHash, expiresAt);
  }

  public void rotate(String refreshTokenHash, Instant expiresAt) {
    this.refreshTokenHash = refreshTokenHash;
    this.expiresAt = expiresAt;
  }

  public boolean isExpired(Instant now) {
    return !expiresAt.isAfter(now);
  }
}
