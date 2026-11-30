package dz.dnd.erp.platform.internal.transport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.config.ConfigurationService;
import dz.dnd.erp.platform.internal.config.ControlRule;
import dz.dnd.erp.platform.internal.config.Parameter;
import dz.dnd.erp.platform.internal.iam.AppRole;
import dz.dnd.erp.platform.internal.iam.RoleService;
import dz.dnd.erp.platform.internal.iam.SodRule;
import dz.dnd.erp.platform.internal.iam.SodService;
import dz.dnd.erp.platform.internal.workflow.WorkflowDefinition;
import dz.dnd.erp.platform.internal.workflow.WorkflowEngine;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Configuration transport between environments (DEV → TEST → PROD): signed, versioned JSON package
 * with a diff preview before import. Objects are applied with the importer's own permissions.
 */
@Service
public class TransportService {

  /** One difference between the package and the target environment. */
  public record Change(String section, String key, String kind, Object current, Object incoming) {
  }

  private final ConfigurationService config;
  private final RoleService roles;
  private final SodService sod;
  private final WorkflowEngine workflow;
  private final AccessControl access;
  private final Actors actors;
  private final JdbcTemplate jdbc;
  private final String signingKey;
  private final String environment;
  private final ObjectMapper json = new ObjectMapper().findAndRegisterModules()
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

  TransportService(ConfigurationService config, RoleService roles, SodService sod, WorkflowEngine workflow,
      AccessControl access, Actors actors, JdbcTemplate jdbc,
      @Value("${erp.transport.signing-key:change-me-transport-key}") String signingKey,
      @Value("${erp.environment:DEV}") String environment) {
    this.config = config;
    this.roles = roles;
    this.sod = sod;
    this.workflow = workflow;
    this.access = access;
    this.actors = actors;
    this.jdbc = jdbc;
    this.signingKey = signingKey;
    this.environment = environment;
  }

  @Transactional
  public Map<String, Object> exportPackage(String version) {
    access.require("platform:transport:create");
    Map<String, Object> content = currentContent();
    Map<String, Object> pkg = new LinkedHashMap<>();
    pkg.put("format", "dd-erp-config/1");
    pkg.put("version", version);
    pkg.put("sourceEnvironment", environment);
    pkg.put("exportedAt", Instant.now().toString());
    pkg.put("exportedBy", actors.current());
    pkg.put("content", content);
    String canonical = canonical(content);
    pkg.put("sha256", sha256(canonical));
    pkg.put("signature", hmac(canonical));
    log("EXPORT", version, sha256(canonical), "sections=" + content.keySet());
    return pkg;
  }

  private Map<String, Object> currentContent() {
    Map<String, Object> content = new TreeMap<>();
    content.put("parameters", sorted(config.listParameters().stream().filter(p -> p.getCompanyId() == null)
        .collect(java.util.stream.Collectors.toMap(p -> p.getKey() + "@" + p.getValidFrom(), TransportService::param,
            (a, b) -> a))));
    content.put("controlRules", sorted(config.listRules().stream().filter(r -> r.getCompanyId() == null)
        .collect(java.util.stream.Collectors.toMap(ControlRule::getCode, TransportService::rule))));
    content.put("roles", sorted(roles.list().stream()
        .collect(java.util.stream.Collectors.toMap(AppRole::getCode, TransportService::role))));
    content.put("sodRules", sorted(sod.listRules().stream()
        .collect(java.util.stream.Collectors.toMap(SodRule::getCode, TransportService::sodRule))));
    content.put("workflows", sorted(workflow.listDefinitions().stream().filter(d -> d.getCompanyId() == null)
        .collect(java.util.stream.Collectors.toMap(WorkflowDefinition::getDocumentType, TransportService::wf,
            (a, b) -> a))));
    return content;
  }

  /** Verifies the signature and returns the differences (nothing is applied). */
  @SuppressWarnings("unchecked")
  public List<Change> diff(Map<String, Object> pkg) {
    access.require("platform:transport:read");
    Map<String, Object> incoming = verified(pkg);
    Map<String, Object> current = currentContent();
    List<Change> changes = new ArrayList<>();
    for (String section : incoming.keySet()) {
      Map<String, Object> in = (Map<String, Object>) incoming.get(section);
      Map<String, Object> cur = (Map<String, Object>) current.getOrDefault(section, Map.of());
      for (Map.Entry<String, Object> e : in.entrySet()) {
        Object now = cur.get(e.getKey());
        Object normalizedIn = json.convertValue(e.getValue(), Object.class);
        Object normalizedNow = now == null ? null : json.convertValue(now, Object.class);
        if (normalizedNow == null) {
          changes.add(new Change(section, e.getKey(), "ADDED", null, normalizedIn));
        } else if (!Objects.equals(normalizedNow, normalizedIn)) {
          changes.add(new Change(section, e.getKey(), "CHANGED", normalizedNow, normalizedIn));
        }
      }
    }
    return changes;
  }

  @Transactional
  @SuppressWarnings("unchecked")
  public List<Change> apply(Map<String, Object> pkg) {
    access.require("platform:transport:admin");
    List<Change> changes = diff(pkg);
    for (Change c : changes) {
      Map<String, Object> v = (Map<String, Object>) c.incoming();
      switch (c.section()) {
        case "parameters" -> config.setParameter(str(v, "key"), null, str(v, "type"), str(v, "value"),
            java.time.LocalDate.parse(str(v, "validFrom")), str(v, "description"));
        case "controlRules" -> {
          ControlRule rule = config.listRules().stream().filter(r -> r.getCode().equals(c.key())
              && r.getCompanyId() == null).findFirst().orElse(null);
          if (rule != null) {
            config.updateRule(rule.getId(), str(v, "mode"), v.get("threshold") == null ? null
                : new BigDecimal(v.get("threshold").toString()), "Transport " + pkg.get("version"));
          }
        }
        case "roles" -> {
          var cmd = new RoleService.RoleCommand(c.key(), str(v, "labelFr"), str(v, "labelAr"), str(v, "labelEn"),
              (Boolean) v.get("mfaRequired"), (Boolean) v.get("active"), Set.copyOf((List<String>) v.get("patterns")));
          if ("ADDED".equals(c.kind())) {
            roles.create(cmd);
          } else {
            roles.update(c.key(), cmd);
          }
        }
        case "sodRules" -> sod.saveRule(c.key(), str(v, "process"), str(v, "description"), str(v, "a"), str(v, "b"),
            str(v, "severity"), Boolean.TRUE.equals(v.get("active")));
        case "workflows" -> workflow.saveDefinition(null, c.key(), str(v, "name"), Boolean.TRUE.equals(v.get("active")),
            json.convertValue(v.get("steps"), json.getTypeFactory().constructCollectionType(List.class,
                WorkflowEngine.StepCommand.class)));
        default -> throw new BusinessException("TRANSPORT_UNKNOWN_SECTION", c.section());
      }
    }
    log("IMPORT", String.valueOf(pkg.get("version")), String.valueOf(pkg.get("sha256")),
        changes.size() + " change(s) from " + pkg.get("sourceEnvironment"));
    return changes;
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> verified(Map<String, Object> pkg) {
    if (!"dd-erp-config/1".equals(pkg.get("format")) || !(pkg.get("content") instanceof Map<?, ?>)) {
      throw new BusinessException("TRANSPORT_FORMAT_INVALID");
    }
    Map<String, Object> content = (Map<String, Object>) pkg.get("content");
    String canonical = canonical(content);
    if (!MessageDigest.isEqual(hmac(canonical).getBytes(StandardCharsets.UTF_8),
        String.valueOf(pkg.get("signature")).getBytes(StandardCharsets.UTF_8))) {
      throw new BusinessException("TRANSPORT_SIGNATURE_INVALID");
    }
    return content;
  }

  private void log(String direction, String version, String sha, String summary) {
    jdbc.update("INSERT INTO platform.transport_log (id, direction, package_version, source_environment, sha256, "
        + "summary, actor, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), direction, version,
        environment, sha, summary, actors.current(), Timestamp.from(Instant.now()));
  }

  private String canonical(Object content) {
    try {
      return json.writeValueAsString(json.convertValue(content, Object.class));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  private String hmac(String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(signingKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String sha256(String body) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(body.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String str(Map<String, Object> v, String key) {
    Object o = v.get(key);
    return o == null ? null : o.toString();
  }

  private static <V> Map<String, V> sorted(Map<String, V> map) {
    return new TreeMap<>(map);
  }

  private static Map<String, Object> param(Parameter p) {
    Map<String, Object> m = new TreeMap<>();
    m.put("key", p.getKey());
    m.put("type", p.getValueType());
    m.put("value", p.getValue());
    m.put("validFrom", p.getValidFrom().toString());
    m.put("description", p.getDescription());
    return m;
  }

  private static Map<String, Object> rule(ControlRule r) {
    Map<String, Object> m = new TreeMap<>();
    m.put("mode", r.getMode());
    m.put("threshold", r.getThreshold() == null ? null : r.getThreshold().stripTrailingZeros().toPlainString());
    return m;
  }

  private static Map<String, Object> role(AppRole r) {
    Map<String, Object> m = new TreeMap<>();
    m.put("labelFr", r.getLabelFr());
    m.put("labelAr", r.getLabelAr());
    m.put("labelEn", r.getLabelEn());
    m.put("mfaRequired", r.isMfaRequired());
    m.put("active", r.isActive());
    m.put("patterns", r.getPatterns().stream().sorted().toList());
    return m;
  }

  private static Map<String, Object> sodRule(SodRule r) {
    Map<String, Object> m = new TreeMap<>();
    m.put("process", r.getProcess());
    m.put("description", r.getDescription());
    m.put("a", r.getPermissionA());
    m.put("b", r.getPermissionB());
    m.put("severity", r.getSeverity());
    m.put("active", r.isActive());
    return m;
  }

  private static Map<String, Object> wf(WorkflowDefinition d) {
    Map<String, Object> m = new TreeMap<>();
    m.put("name", d.getName());
    m.put("active", d.isActive());
    m.put("steps", d.getSteps().stream().map(s -> {
      Map<String, Object> step = new TreeMap<>();
      step.put("sequence", s.getSequenceNo());
      step.put("name", s.getName());
      step.put("approverRole", s.getApproverRole());
      step.put("minAmount", s.getMinAmount() == null ? null : s.getMinAmount().stripTrailingZeros().toPlainString());
      step.put("maxAmount", s.getMaxAmount() == null ? null : s.getMaxAmount().stripTrailingZeros().toPlainString());
      step.put("conditionAttribute", s.getConditionAttribute());
      step.put("conditionValues", s.getConditionValues());
      step.put("escalationHours", s.getEscalationHours());
      step.put("escalationRole", s.getEscalationRole());
      return step;
    }).toList());
    return m;
  }
}
