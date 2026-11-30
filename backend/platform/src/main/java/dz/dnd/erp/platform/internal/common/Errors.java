package dz.dnd.erp.platform.internal.common;

import dz.dnd.erp.platform.api.BusinessException;
import org.springframework.http.HttpStatus;

/** Frequently used business errors. */
public final class Errors {

  private Errors() {
  }

  public static BusinessException notFound(String entity, Object id) {
    return new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", entity, String.valueOf(id));
  }

  public static BusinessException conflict(String code, Object... args) {
    return new BusinessException(HttpStatus.CONFLICT, code, args);
  }

  public static BusinessException forbidden(String code, Object... args) {
    return new BusinessException(HttpStatus.FORBIDDEN, code, args);
  }
}
