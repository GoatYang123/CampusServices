/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.slf4j.Logger
 *  org.slf4j.LoggerFactory
 *  org.springframework.http.HttpStatus
 *  org.springframework.http.HttpStatusCode
 *  org.springframework.http.ResponseEntity
 *  org.springframework.validation.FieldError
 *  org.springframework.web.bind.MethodArgumentNotValidException
 *  org.springframework.web.bind.annotation.ExceptionHandler
 *  org.springframework.web.bind.annotation.RestControllerAdvice
 *  org.springframework.web.multipart.MaxUploadSizeExceededException
 */
package campus.melody.web;

import campus.melody.web.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(value={BusinessException.class})
    ResponseEntity<Map<String, Object>> handleBusiness(BusinessException businessException) {
        return this.error(businessException.status(), businessException.getMessage());
    }

    @ExceptionHandler(value={MethodArgumentNotValidException.class})
    ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException methodArgumentNotValidException) {
        FieldError fieldError = methodArgumentNotValidException.getBindingResult().getFieldError();
        String string = fieldError == null ? "\u63d0\u4ea4\u5185\u5bb9\u4e0d\u7b26\u5408\u8981\u6c42" : fieldError.getDefaultMessage();
        return this.error(HttpStatus.BAD_REQUEST, string);
    }

    @ExceptionHandler(value={MaxUploadSizeExceededException.class})
    ResponseEntity<Map<String, Object>> handleUploadLimit(MaxUploadSizeExceededException maxUploadSizeExceededException) {
        return this.error(HttpStatus.PAYLOAD_TOO_LARGE, "Images are limited to 2M, avatars to 1M, videos to 100M, and TXT files to 1 MB / \u8bba\u575b\u56fe\u7247\u4e0d\u80fd\u8d85\u8fc7 2M\uff0c\u5934\u50cf\u4e0d\u80fd\u8d85\u8fc7 1M\uff0c\u89c6\u9891\u4e0d\u80fd\u8d85\u8fc7 100M\uff0cTXT \u6587\u4ef6\u4e0d\u80fd\u8d85\u8fc7 1 MB");
    }

    @ExceptionHandler(value={NoResourceFoundException.class})
    ResponseEntity<Map<String, Object>> handleNotFound(NoResourceFoundException exception) {
        return this.error(HttpStatus.NOT_FOUND, "Resource not found / 请求的资源不存在");
    }

    @ExceptionHandler(value={Exception.class})
    ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception) {
        log.error("\u672a\u5904\u7406\u7684\u670d\u52a1\u5668\u5f02\u5e38", (Throwable)exception);
        return this.error(HttpStatus.INTERNAL_SERVER_ERROR, "\u670d\u52a1\u5668\u6682\u65f6\u65e0\u6cd5\u5904\u7406\u8bf7\u6c42\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5");
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus httpStatus, String string) {
        LinkedHashMap<String, Object> linkedHashMap = new LinkedHashMap<String, Object>();
        linkedHashMap.put("success", false);
        linkedHashMap.put("message", string);
        return ResponseEntity.status((HttpStatusCode)httpStatus).body(linkedHashMap);
    }
}
