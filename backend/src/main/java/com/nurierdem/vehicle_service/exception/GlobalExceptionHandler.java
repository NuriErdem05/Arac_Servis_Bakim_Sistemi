package com.nurierdem.vehicle_service.exception;

import com.nurierdem.vehicle_service.dto.ApiErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.BearerTokenError;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationError(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fields.putIfAbsent(error.getField(), error.getDefaultMessage() != null
                        ? error.getDefaultMessage() : "Geçersiz değer."));
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(new ApiErrorResponse(400, "Gönderilen bilgileri kontrol edin.", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<ApiErrorResponse> handleInvalidRequest(Exception exception) {
        String message = switch (exception) {
            case MissingServletRequestParameterException missing -> "Zorunlu parametre eksik: " + missing.getParameterName();
            case MethodArgumentTypeMismatchException mismatch -> "Parametre değeri geçersiz: " + mismatch.getName();
            default -> "İstek biçimi veya alan değerleri geçersiz.";
        };
        return response(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY, message);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(AuthenticationException exception) {
        HttpStatus status = HttpStatus.UNAUTHORIZED;
        String challenge = "Bearer";
        if (exception instanceof OAuth2AuthenticationException oauth && oauth.getError() instanceof BearerTokenError error) {
            status = error.getHttpStatus();
            challenge = status == HttpStatus.BAD_REQUEST
                    ? "Bearer error=\"invalid_request\"" : "Bearer error=\"invalid_token\"";
        }
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, challenge);
        return response(status, headers, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied() {
        return error(HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleConcurrentUpdate() {
        return error(HttpStatus.CONFLICT);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraint(DataIntegrityViolationException exception) {
        if (exception instanceof DuplicateKeyException || exception.getMostSpecificCause() instanceof SQLException sql
                && ("23505".equals(sql.getSQLState()) || "23503".equals(sql.getSQLState()))) {
            return error(HttpStatus.CONFLICT);
        }
        return serverError(exception, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    public ResponseEntity<ApiErrorResponse> handleUnavailable(Exception exception) {
        return serverError(exception, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleException(Exception exception) {
        if (exception instanceof ErrorResponse error) {
            HttpStatusCode status = error.getStatusCode();
            String reason = exception instanceof ResponseStatusException business && status.is4xxClientError()
                    ? business.getReason() : null;
            if (status.is5xxServerError()) {
                log.error("Sunucu hatası {}", status.value(), exception);
            }
            return response(status, error.getHeaders(), reason);
        }
        return serverError(exception, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private ResponseEntity<ApiErrorResponse> serverError(Exception exception, HttpStatus status) {
        log.error("Sunucu hatası {}", status.value(), exception);
        return error(status);
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status) {
        return response(status, HttpHeaders.EMPTY, null);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatusCode status, HttpHeaders headers, String reason) {
        String message = reason == null || reason.isBlank() ? defaultMessage(status.value()) : reason;
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON)
                .body(new ApiErrorResponse(status.value(), message, Map.of()));
    }

    private String defaultMessage(int status) {
        return switch (status) {
            case 400 -> "İstek biçimi veya alan değerleri geçersiz.";
            case 401 -> "Oturumunuz geçersiz veya süresi dolmuş. Lütfen tekrar giriş yapın.";
            case 403 -> "Bu işlem için yetkiniz bulunmuyor.";
            case 404 -> "İstenen kayıt veya adres bulunamadı.";
            case 405 -> "Bu adres için istek yöntemi desteklenmiyor.";
            case 406 -> "İstenen yanıt biçimi desteklenmiyor.";
            case 409 -> "İşlem mevcut kayıtlarla çakışıyor. Bilgileri kontrol edip tekrar deneyin.";
            case 413 -> "Gönderilen veri izin verilen boyutu aşıyor.";
            case 415 -> "Gönderilen içerik türü desteklenmiyor.";
            case 422 -> "Gönderilen bilgiler işlenemedi.";
            case 429 -> "Çok fazla istek gönderildi. Biraz bekleyip tekrar deneyin.";
            case 503 -> "Hizmet geçici olarak kullanılamıyor. Lütfen daha sonra tekrar deneyin.";
            default -> status >= 500 ? "Sunucu işlemi tamamlayamadı. Lütfen daha sonra tekrar deneyin."
                    : "İşlem gerçekleştirilemedi.";
        };
    }
}
