package dz.dnd.erp.platform.internal.web;

import dz.dnd.erp.platform.api.BusinessException;
import java.net.URI;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Converts errors to RFC 9457 problem details carrying a stable business {@code code} and a message
 * translated in the caller's language (Accept-Language: fr, ar, en).
 */
@RestControllerAdvice
class GlobalExceptionHandler {

  private static final String TYPE_BASE = "https://errors.dd-erp.dz/";

  private final MessageSource messages;

  GlobalExceptionHandler(MessageSource messages) {
    this.messages = messages;
  }

  @ExceptionHandler(BusinessException.class)
  ProblemDetail business(BusinessException ex) {
    return problem(ex.getStatus(), ex.getCode(), ex.getArgs());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail validation(MethodArgumentNotValidException ex) {
    ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    pd.setProperty("fields", ex.getBindingResult().getFieldErrors().stream()
        .map(f -> java.util.Map.of("field", f.getField(),
            "message", String.valueOf(f.getDefaultMessage())))
        .toList());
    return pd;
  }

  @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
  ProblemDetail concurrentUpdate(ObjectOptimisticLockingFailureException ex) {
    return problem(HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION");
  }

  private ProblemDetail problem(HttpStatus status, String code, Object... args) {
    Locale locale = LocaleContextHolder.getLocale();
    String message = messages.getMessage("error." + code, args, null, locale);
    if (message == null && code.startsWith("SOD_")) {
      message = messages.getMessage("error.SOD_EXECUTION", new Object[] {code.substring(4)}, code, locale);
    }
    if (message == null) {
      message = code;
    }
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, message);
    pd.setType(URI.create(TYPE_BASE + code));
    pd.setTitle(code);
    pd.setProperty("code", code);
    return pd;
  }
}
