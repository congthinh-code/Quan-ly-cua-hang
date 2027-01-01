package com.packagedfoodstore.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Chỉ áp dụng cho @RestController, không ảnh hưởng các trang Thymeleaf. */
@RestControllerAdvice(annotations = RestController.class)
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG =
            LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handleInvalidInput(InvalidInputException exception) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleConflict(ConflictException exception) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, exception.getMessage());
    }

    // Lỗi phân quyền do Spring Security xử lý, xem SecurityConfig
    @ExceptionHandler({
            AccessDeniedException.class,
            AuthenticationException.class
    })
    void rethrowSecurityException(RuntimeException exception) {
        throw exception;
    }

    /** Ghi chi tiết vào log, không gửi chi tiết cho người dùng. */
    @ExceptionHandler
    ProblemDetail handleUnexpected(Exception exception) {
        LOG.error("Lỗi hệ thống khi xử lý API", exception);

        return ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Hệ thống gặp lỗi, vui lòng thử lại sau");
    }

    /** JSON sai cú pháp hoặc sai kiểu dữ liệu. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        ProblemDetail body = ProblemDetail.forStatusAndDetail(
                status, "Nội dung JSON không hợp lệ");

        return handleExceptionInternal(
                exception, body, headers, status, request);
    }
}
