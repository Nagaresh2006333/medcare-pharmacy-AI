package com.example.medcare;

import com.example.medcare.exception.BadRequestException;
import com.example.medcare.exception.GlobalExceptionHandler;
import io.jsonwebtoken.ExpiredJwtException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void outOfStockBadRequest_returns400WithClearMessageAndNoStackTrace() {
        var res = handler.handleApiException(new BadRequestException("Pacimol 650 is out of stock."));
        Map<String, Object> body = res.getBody();

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("message")).isEqualTo("Pacimol 650 is out of stock.");
        assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
    }

    @Test
    void expiredJwt_returns401WithClearSessionExpiredMessage() {
        var res = handler.handleExpiredJwt(new ExpiredJwtException(null, null, "JWT expired"));
        Map<String, Object> body = res.getBody();

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(401);
        assertThat(String.valueOf(body.get("message"))).contains("session has expired");
        assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
    }

    @Test
    void accessDenied_returns403() {
        var res = handler.handleAccessDenied(new AccessDeniedException("denied"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(res.getBody()).doesNotContainKeys("trace", "stackTrace", "exception");
    }

    @Test
    void dataIntegrityViolation_returns409ConflictWithoutLeakingSql() {
        var res = handler.handleDataIntegrity(
                new DataIntegrityViolationException("ERROR: duplicate key value violates constraint idx_users_email")
        );
        Map<String, Object> body = res.getBody();

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(String.valueOf(body.get("message"))).doesNotContain("idx_users_email");
        assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
    }

    @Test
    void unhandledException_returns500WithSafeGenericMessageAndNoInternalDetails() {
        var res = handler.handleGeneric(new RuntimeException("jdbc:mysql://secret-internal-host:3306 failed"));
        Map<String, Object> body = res.getBody();

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(body).isNotNull();
        assertThat(body.get("status")).isEqualTo(500);
        assertThat(body.get("details")).isNull();
        assertThat(String.valueOf(body.get("message"))).doesNotContain("secret-internal-host");
        assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
    }
}
