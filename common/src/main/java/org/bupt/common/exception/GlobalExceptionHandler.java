package org.bupt.common.exception;

import org.bupt.common.response.R;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.ErrorResponse;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.security.oauth2.jwt.JwtException.class)
    public ResponseEntity<R<Void>> unauthorized(Exception ex) {
        return response(ErrorCode.UNAUTHORIZED);
    }

    @ExceptionHandler({org.springframework.data.redis.RedisConnectionFailureException.class,
            org.springframework.dao.QueryTimeoutException.class})
    public ResponseEntity<R<Void>> unavailable(Exception ex) {
        return response(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<R<Void>> business(BusinessException ex) {
        return ResponseEntity.status(Integer.parseInt(ex.code().getCode()))
                .body(R.fail(ex.code().getCode(), ex.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<R<Void>> uploadTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(413).body(R.fail("413", "上传文件超过大小限制"));
    }

    @ExceptionHandler({BindException.class, HttpMessageNotReadableException.class,
            HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            jakarta.validation.ConstraintViolationException.class})
    public ResponseEntity<R<Void>> invalid(Exception ex) {
        return response(ErrorCode.BAD_REQUEST);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<R<Void>> denied(AccessDeniedException ex) {
        return response(ErrorCode.FORBIDDEN);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> unexpected(Exception ex) {
        // Keep framework HTTP errors (404/405/415) while never returning internal exception details.
        if (ex instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(error.getStatusCode())
                    .body(R.fail(String.valueOf(error.getStatusCode().value()), "请求无法处理"));
        }
        // Do not log exception messages: database binding failures may contain credentials.
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Unhandled exception type: {}", ex.getClass().getName());
        return response(ErrorCode.INTERNAL_ERROR);
    }

    private ResponseEntity<R<Void>> response(ErrorCode code) {
        return ResponseEntity.status(Integer.parseInt(code.getCode())).body(R.fail(code));
    }
}
