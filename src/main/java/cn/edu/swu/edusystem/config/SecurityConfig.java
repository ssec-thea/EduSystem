package cn.edu.swu.edusystem.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import cn.edu.swu.edusystem.common.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper, cn.edu.swu.edusystem.auth.JwtAuthFilter jwtFilter) throws Exception {
        return http.csrf(csrf -> csrf.disable()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .formLogin(f -> f.disable()).httpBasic(b -> b.disable())
            .exceptionHandling(e -> e.authenticationEntryPoint((q,r,x)->write(r,mapper,401,"UNAUTHENTICATED","请登录后重试"))
                .accessDeniedHandler((q,r,x)->write(r,mapper,403,"FORBIDDEN","无权访问该资源")))
            .authorizeHttpRequests(a -> a.requestMatchers("/health","/auth/login","/","/index.html","/teacher.html","/admin.html","/assets/**").permitAll()
                .requestMatchers("/auth/**").authenticated().requestMatchers("/student/**").hasRole("STUDENT")
                .requestMatchers("/teacher/**").hasRole("TEACHER").requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()).addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class).build();
    }
    private static void write(HttpServletResponse r,ObjectMapper m,int status,String code,String msg)throws IOException{
        r.setStatus(status);r.setContentType(MediaType.APPLICATION_JSON_VALUE);r.setCharacterEncoding("UTF-8");m.writeValue(r.getWriter(),ApiResponse.error(code,msg));
    }
}
