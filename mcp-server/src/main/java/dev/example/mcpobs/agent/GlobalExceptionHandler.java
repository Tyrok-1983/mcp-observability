package dev.example.mcpobs.agent;

import dev.example.mcpobs.core.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** REST-ошибки в формате RFC 7807 (application/problem+json). */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail invalid(MethodArgumentNotValidException e) {
        var error = e.getBindingResult().getFieldErrors().stream().findFirst();
        return problem(HttpStatus.BAD_REQUEST,
                error.map(fe -> fe.getField() + ": " + fe.getDefaultMessage()).orElse("Некорректный запрос"));
    }

    /** Некорректный тип или отсутствие query-параметра — 400, а не голый 500. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ProblemDetail badQueryParameter(Exception e) {
        return problem(HttpStatus.BAD_REQUEST, JsonUtils.safeMessage(e));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail badRequest(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail internal(IllegalStateException e) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, e.getMessage());
    }

    /** Любая непойманная ошибка: детали не утекают клиенту, причина — в лог. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail unexpected(Exception e) {
        log.error("Необработанное исключение в REST-слое", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера");
    }

    private static ProblemDetail problem(HttpStatus status, String detail) {
        ProblemDetail pd = ProblemDetail.forStatus(status);
        pd.setTitle(status == HttpStatus.BAD_REQUEST ? "Bad Request" : "Internal Error");
        pd.setDetail(detail);
        return pd;
    }
}
