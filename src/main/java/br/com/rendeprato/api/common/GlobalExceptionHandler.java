package br.com.rendeprato.api.common;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException ex) {
        return buildProblemDetail(HttpStatus.UNPROCESSABLE_ENTITY, "Regra de negocio nao atendida", ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        return buildProblemDetail(HttpStatus.CONFLICT, "Conflito de cadastro", ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return buildProblemDetail(HttpStatus.NOT_FOUND, "Recurso nao encontrado", ex.getMessage());
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    public ProblemDetail handleServiceUnavailable(ServiceUnavailableException ex) {
        return buildProblemDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Servico temporariamente indisponivel",
                ex.getMessage());
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ProblemDetail handleUnauthorized(UnauthorizedException ex) {
        return buildProblemDetail(HttpStatus.UNAUTHORIZED, "Nao autenticado", ex.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return buildProblemDetail(HttpStatus.FORBIDDEN, "Acesso negado", ex.getMessage());
    }

    @ExceptionHandler(QuotaExceededException.class)
    public ProblemDetail handleQuotaExceeded(QuotaExceededException ex) {
        ProblemDetail detail = buildProblemDetail(
                HttpStatus.PAYMENT_REQUIRED,
                "Cota do plano gratuito excedida",
                ex.getMessage());
        detail.setProperty("code", ex.getCode());
        detail.setProperty("resource", ex.getResource());
        detail.setProperty("used", ex.getUsed());
        detail.setProperty("limit", ex.getLimit());
        detail.setProperty("effectiveTier", ex.getEffectiveTier());
        return detail;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableMessage(HttpMessageNotReadableException ex) {
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Erro de validacao",
                "Corpo da requisicao invalido ou malformado.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Erro de validacao",
                "Parametro invalido na requisicao: " + ex.getName());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return buildProblemDetail(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Arquivo excede o tamanho maximo",
                "O arquivo enviado excede o limite maximo permitido (5 MB).");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ProblemDetail handleMissingPart(MissingServletRequestPartException ex) {
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Erro de validacao",
                "Parte obrigatoria ausente no upload multipart: " + ex.getRequestPartName());
    }

    @ExceptionHandler(MultipartException.class)
    public ProblemDetail handleMultipartError(MultipartException ex) {
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Erro de upload multipart",
                "Nao foi possivel processar a requisicao multipart enviada.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .toList();

        return validationProblemDetail(errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<String> errors = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .toList();

        return validationProblemDetail(errors);
    }

    private ProblemDetail validationProblemDetail(List<String> errors) {
        ProblemDetail detail = buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Erro de validacao",
                "Dados invalidos na requisicao.");
        detail.setProperty("errors", errors);
        return detail;
    }

    private ProblemDetail buildProblemDetail(HttpStatus status, String title, String message) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setTitle(title);
        return detail;
    }
}
