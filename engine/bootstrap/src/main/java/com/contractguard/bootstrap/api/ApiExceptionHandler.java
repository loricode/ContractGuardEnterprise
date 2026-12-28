package com.contractguard.bootstrap.api;

import com.contractguard.application.ConflictException;
import com.contractguard.application.InvalidRequestException;
import com.contractguard.application.NotFoundException;
import com.contractguard.application.contract.InvalidComparisonException;
import com.contractguard.application.contract.InvalidContractException;
import com.contractguard.domain.analysis.ContractTooComplexException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Todos los errores usan el formato estándar RFC 9457 (application/problem+json). */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handle(NotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(ConflictException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidRequestException exception) {
        return withErrors(HttpStatus.BAD_REQUEST, "La solicitud no es válida", exception.errors());
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidContractException exception) {
        return withErrors(HttpStatus.valueOf(422), "El contrato no es válido", exception.errors());
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidComparisonException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(422), "Hay contratos no válidos");
        problem.setProperty("baseErrors", exception.baseErrors());
        problem.setProperty("headErrors", exception.headErrors());
        return problem;
    }

    @ExceptionHandler
    ProblemDetail handle(ContractTooComplexException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(422), exception.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(TaskRejectedException exception) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "Hay demasiados análisis en curso; inténtalo de nuevo");
    }

    @ExceptionHandler
    ProblemDetail handle(Exception exception) {
        LOG.error("Error no controlado", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        var errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage()).sorted().toList();
        return ResponseEntity.badRequest()
                .body(withErrors(HttpStatus.BAD_REQUEST, "La solicitud no es válida", errors));
    }

    private static ProblemDetail withErrors(HttpStatus status, String detail, List<String> errors) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("errors", errors);
        return problem;
    }
}
