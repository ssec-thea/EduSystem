package cn.edu.swu.edusystem.auth;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
 private final SecretKey key; private final long ttl;
 public JwtService(@Value("${app.jwt.secret:}") String secret,@Value("${app.jwt.expiration-seconds:7200}") long ttl){
  if(secret==null||secret.length()<32) throw new IllegalStateException("JWT_SECRET must contain at least 32 characters");
  this.key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));this.ttl=ttl;
 }
 public long getTtl(){return ttl;}
 public String issue(UserAccount u,UUID jti){Instant now=Instant.now();return Jwts.builder().subject(u.getId().toString()).claim("username",u.getUsername()).claim("role",u.getRole()).id(jti.toString()).issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(ttl))).signWith(key).compact();}
 public Claims parse(String token){return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();}
}
