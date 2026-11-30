package dz.dnd.erp.platform.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Dated, company-specific parameters (fallback to global value). Nothing is hard-coded. */
public interface Parameters {

  Optional<String> get(String key, UUID companyId, LocalDate date);

  default String string(String key, UUID companyId, String defaultValue) {
    return get(key, companyId, LocalDate.now()).orElse(defaultValue);
  }

  default BigDecimal decimal(String key, UUID companyId, BigDecimal defaultValue) {
    return get(key, companyId, LocalDate.now()).map(BigDecimal::new).orElse(defaultValue);
  }

  default int integer(String key, UUID companyId, int defaultValue) {
    return get(key, companyId, LocalDate.now()).map(Integer::parseInt).orElse(defaultValue);
  }

  default boolean bool(String key, UUID companyId, boolean defaultValue) {
    return get(key, companyId, LocalDate.now()).map(Boolean::parseBoolean).orElse(defaultValue);
  }
}
