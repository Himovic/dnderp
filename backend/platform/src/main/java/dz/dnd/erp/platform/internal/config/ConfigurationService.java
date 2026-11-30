package dz.dnd.erp.platform.internal.config;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.ConfigurationCatalog;
import dz.dnd.erp.platform.api.ControlRules;
import dz.dnd.erp.platform.api.Parameters;
import dz.dnd.erp.platform.internal.common.Errors;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Parameters and internal-control rules: lookup (company value, else global) and administration. */
@Service
@Transactional
public class ConfigurationService implements Parameters, ControlRules {

  private final ParameterRepository parameters;
  private final ControlRuleRepository rules;
  private final List<ConfigurationCatalog> catalogs;
  private final AccessControl access;
  private final AuditTrail audit;

  ConfigurationService(ParameterRepository parameters, ControlRuleRepository rules,
      List<ConfigurationCatalog> catalogs, AccessControl access, AuditTrail audit) {
    this.parameters = parameters;
    this.rules = rules;
    this.catalogs = catalogs;
    this.access = access;
    this.audit = audit;
  }

  /** Creates missing defaults declared by modules (never overwrites administrator values). */
  @EventListener(ApplicationReadyEvent.class)
  public void synchroniseDefaults() {
    for (ConfigurationCatalog catalog : catalogs) {
      for (ConfigurationCatalog.ParameterDefinition p : catalog.parameters()) {
        if (!parameters.existsByKey(p.key())) {
          parameters.save(new Parameter(p.key(), null, p.type(), p.defaultValue(), null, p.description()));
        }
      }
      for (ConfigurationCatalog.ControlRuleDefinition r : catalog.controlRules()) {
        if (!rules.existsByCodeAndCompanyIdIsNull(r.code())) {
          rules.save(new ControlRule(r.code(), null, r.defaultMode().name(), r.defaultThreshold(), r.description()));
        }
      }
    }
  }

  // ---- Parameters ----

  @Override
  @Transactional(readOnly = true)
  public Optional<String> get(String key, UUID companyId, LocalDate date) {
    return parameters.candidates(key, companyId, date == null ? LocalDate.now() : date).stream().findFirst()
        .map(Parameter::getValue);
  }

  @Transactional(readOnly = true)
  public List<Parameter> listParameters() {
    access.require("platform:parameter:read");
    return parameters.findAllByOrderByKeyAscValidFromDesc();
  }

  /** Sets a value from a date (a new dated version is created; history is kept). */
  public Parameter setParameter(String key, UUID companyId, String valueType, String value, LocalDate validFrom,
      String description) {
    access.require("platform:parameter:admin");
    validate(valueType, value);
    LocalDate from = validFrom == null ? LocalDate.now() : validFrom;
    Optional<Parameter> sameVersion = parameters.candidates(key, companyId, from).stream()
        .filter(p -> java.util.Objects.equals(p.getCompanyId(), companyId) && p.getValidFrom().equals(from))
        .findFirst();
    String before = get(key, companyId, from).orElse(null);
    Parameter saved = sameVersion.map(p -> {
      p.setValue(value);
      return p;
    }).orElseGet(() -> parameters.save(new Parameter(key, companyId, valueType, value, from, description)));
    audit.record("platform", "Parameter", key, "SET", before == null ? null : Map.of("value", before),
        Map.of("value", value, "validFrom", from.toString()), null, companyId);
    return saved;
  }

  private static void validate(String type, String value) {
    try {
      switch (type) {
        case "DECIMAL" -> new BigDecimal(value);
        case "INTEGER" -> Integer.parseInt(value);
        case "BOOLEAN" -> {
          if (!"true".equals(value) && !"false".equals(value)) {
            throw new IllegalArgumentException(value);
          }
        }
        default -> {
          // STRING and JSON are free text
        }
      }
    } catch (IllegalArgumentException e) {
      throw new BusinessException("PARAMETER_INVALID_VALUE", value, type);
    }
  }

  // ---- ControlRules ----

  @Override
  @Transactional(readOnly = true)
  public Optional<Rule> rule(String code, UUID companyId) {
    return rules.candidates(code, companyId).stream().findFirst()
        .map(r -> new Rule(r.getCode(), Mode.valueOf(r.getMode()), r.getThreshold()));
  }

  @Override
  @Transactional(readOnly = true)
  public Outcome enforce(String code, UUID companyId, boolean violated, Object... args) {
    if (!violated) {
      return Outcome.pass(code);
    }
    Mode mode = rule(code, companyId).map(Rule::mode).orElse(Mode.BLOCK);
    return switch (mode) {
      case BLOCK -> throw new BusinessException(code, args);
      case WARN -> new Outcome(code, true);
      case OFF -> Outcome.pass(code);
    };
  }

  @Override
  @Transactional(readOnly = true)
  public Outcome enforceMax(String code, UUID companyId, BigDecimal actual, Object... args) {
    BigDecimal threshold = rule(code, companyId).map(Rule::threshold).orElse(null);
    boolean violated = threshold != null && actual != null && actual.compareTo(threshold) > 0;
    return enforce(code, companyId, violated, args);
  }

  @Transactional(readOnly = true)
  public List<ControlRule> listRules() {
    access.require("platform:parameter:read");
    return rules.findAllByOrderByCode();
  }

  public ControlRule updateRule(UUID id, String mode, BigDecimal threshold, String reason) {
    access.require("platform:parameter:admin");
    if (reason == null || reason.isBlank()) {
      throw new BusinessException("REASON_REQUIRED");
    }
    Mode.valueOf(mode);
    ControlRule rule = rules.findById(id).orElseThrow(() -> Errors.notFound("ControlRule", id));
    Map<String, Object> before = Map.of("mode", rule.getMode(), "threshold", String.valueOf(rule.getThreshold()));
    rule.update(mode, threshold);
    audit.record("platform", "ControlRule", rule.getCode(), "UPDATE", before,
        Map.of("mode", mode, "threshold", String.valueOf(threshold)), reason, rule.getCompanyId());
    return rule;
  }

  /** Company-specific override of a global rule. */
  public ControlRule overrideForCompany(String code, UUID companyId, String mode, BigDecimal threshold,
      String reason) {
    access.require("platform:parameter:admin");
    ControlRule global = rules.candidates(code, null).stream().findFirst()
        .orElseThrow(() -> Errors.notFound("ControlRule", code));
    ControlRule rule = rules.save(new ControlRule(code, companyId, mode, threshold, global.getDescription()));
    audit.record("platform", "ControlRule", code, "OVERRIDE", null,
        Map.of("mode", mode, "threshold", String.valueOf(threshold)), reason, companyId);
    return rule;
  }
}
