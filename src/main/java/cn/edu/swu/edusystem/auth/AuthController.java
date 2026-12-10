package cn.edu.swu.edusystem.auth;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/auth")
public class AuthController {
 private final UserRepository users;private final AuthSessionRepository sessions;private final PasswordEncoder encoder;private final JwtService jwt;
 public AuthController(UserRepository users,AuthSessionRepository sessions,PasswordEncoder encoder,JwtService jwt){this.users=users;this.sessions=sessions;this.encoder=encoder;this.jwt=jwt;}
 public record LoginRequest(@NotBlank String username,@NotBlank String password){}
 @PostMapping("/login") @Transactional
 public ApiResponse<?> login(@Valid @RequestBody LoginRequest body){
  UserAccount user=users.findByUsername(body.username()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"账号或密码错误"));
  if(!"active".equals(user.getAccountStatus())||!encoder.matches(body.password(),user.getPasswordHash()))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"账号或密码错误");
  UUID jti=UUID.randomUUID();LocalDateTime expires=LocalDateTime.now().plusSeconds(jwt.getTtl());sessions.save(new AuthSession(user,jti,expires));
  return ApiResponse.ok(Map.of("token",jwt.issue(user,jti),"userId",user.getId(),"username",user.getUsername(),"role",user.getRole(),"expiresIn",jwt.getTtl()));
 }
 @GetMapping("/profile")
 public ApiResponse<?> profile(org.springframework.security.core.Authentication a){Long id=Long.valueOf(a.getName());UserAccount u=users.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));return ApiResponse.ok(Map.of("userId",u.getId(),"username",u.getUsername(),"role",u.getRole(),"status",u.getAccountStatus()));}
 @PostMapping("/logout") @Transactional
 public ApiResponse<?> logout(@RequestHeader("Authorization") String auth){String token=auth.substring(7);var claims=jwt.parse(token);sessions.findByTokenJti(claims.getId()).ifPresent(AuthSession::revoke);return ApiResponse.ok(Map.of("loggedOut",true));}
}
