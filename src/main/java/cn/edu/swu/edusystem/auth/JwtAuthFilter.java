package cn.edu.swu.edusystem.auth;

import io.jsonwebtoken.Claims;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.LocalDateTime;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {
 private final JwtService jwt;private final AuthSessionRepository sessions;
 public JwtAuthFilter(JwtService jwt,AuthSessionRepository sessions){this.jwt=jwt;this.sessions=sessions;}
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
  String h=req.getHeader("Authorization");if(h!=null&&h.startsWith("Bearer "))try{
   Claims c=jwt.parse(h.substring(7));AuthSession s=sessions.findByTokenJti(c.getId()).orElseThrow();
   if(s.getRevokedAt()!=null||s.getExpiresAt().isBefore(LocalDateTime.now()))throw new IllegalArgumentException("revoked");
   var auth=new UsernamePasswordAuthenticationToken(c.getSubject(),null,java.util.List.of(new SimpleGrantedAuthority("ROLE_"+c.get("role",String.class).toUpperCase())));
   SecurityContextHolder.getContext().setAuthentication(auth);
  }catch(Exception ignored){SecurityContextHolder.clearContext();}
  chain.doFilter(req,res);
 }
}
