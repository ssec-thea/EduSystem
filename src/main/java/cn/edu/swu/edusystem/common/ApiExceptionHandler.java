package cn.edu.swu.edusystem.common;

import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
 private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
 @ExceptionHandler(MethodArgumentNotValidException.class) ResponseEntity<?> invalid(MethodArgumentNotValidException e){return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER","请求参数错误"));}
 @ExceptionHandler(ConstraintViolationException.class) ResponseEntity<?> constraint(ConstraintViolationException e){return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER","请求参数错误"));}
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<?> status(ResponseStatusException e){int n=e.getStatusCode().value();String code=switch(n){case 401->"UNAUTHENTICATED";case 403->"FORBIDDEN";case 404->"RESOURCE_NOT_FOUND";case 409->"BUSINESS_CONFLICT";default->"INVALID_PARAMETER";};return ResponseEntity.status(n).body(ApiResponse.error(code,e.getReason()==null?"请求失败":e.getReason()));}
 @ExceptionHandler(Exception.class) ResponseEntity<?> failure(Exception e){log.error("未处理的服务端异常",e);return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResponse.error("INTERNAL_ERROR","服务器内部错误"));}
}
