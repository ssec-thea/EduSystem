package cn.edu.swu.edusystem.auth;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name="auth_sessions")
public class AuthSession {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="auth_session_id") private Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false) private UserAccount user;
 @Column(name="token_jti",nullable=false,unique=true,columnDefinition="CHAR(36)") private String tokenJti;
 @Column(name="expires_at",nullable=false) private LocalDateTime expiresAt;
 @Column(name="revoked_at") private LocalDateTime revokedAt;
 protected AuthSession(){}
 public AuthSession(UserAccount user,UUID jti,LocalDateTime expiresAt){this.user=user;this.tokenJti=jti.toString();this.expiresAt=expiresAt;}
 public String getTokenJti(){return tokenJti;} public LocalDateTime getExpiresAt(){return expiresAt;} public LocalDateTime getRevokedAt(){return revokedAt;}
 public void revoke(){revokedAt=LocalDateTime.now();}
}
