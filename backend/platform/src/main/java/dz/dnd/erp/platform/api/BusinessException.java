package dz.dnd.erp.platform.api;

import java.util.Arrays;
import org.springframework.http.HttpStatus;

/**
 * Business rule violation. The {@code code} is stable (e.g. {@code PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED})
 * and is translated through the {@code error.<code>} message key in FR/AR/EN.
 */
public class BusinessException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String code;
  private final transient Object[] args;
  private final HttpStatus status;

  public BusinessException(String code, Object... args) {
    this(HttpStatus.UNPROCESSABLE_ENTITY, code, args);
  }

  public BusinessException(HttpStatus status, String code, Object... args) {
    super(code);
    this.code = code;
    this.args = args == null ? new Object[0] : args.clone();
    this.status = status;
  }

  public String getCode() {
    return code;
  }

  public Object[] getArgs() {
    return Arrays.copyOf(args, args.length);
  }

  public HttpStatus getStatus() {
    return status;
  }
}
