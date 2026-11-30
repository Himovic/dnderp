package dz.dnd.erp.platform.api;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Parameterisable internal controls (PCI): each rule has a mode (BLOCK, WARN, OFF) and an optional
 * threshold, per company with global fallback.
 */
public interface ControlRules {

  enum Mode { BLOCK, WARN, OFF }

  record Rule(String code, Mode mode, BigDecimal threshold) {
  }

  /** Outcome of a check: passed, or a warning that the caller must surface to the user. */
  record Outcome(String code, boolean warning) {
    public static Outcome pass(String code) {
      return new Outcome(code, false);
    }
  }

  Optional<Rule> rule(String code, UUID companyId);

  /**
   * Applies the rule when {@code violated} is true: BLOCK throws {@link BusinessException} with the
   * rule code, WARN returns a warning outcome, OFF passes.
   */
  Outcome enforce(String code, UUID companyId, boolean violated, Object... args);

  /** Convenience: violated when {@code actual} exceeds the rule threshold. */
  Outcome enforceMax(String code, UUID companyId, BigDecimal actual, Object... args);
}
