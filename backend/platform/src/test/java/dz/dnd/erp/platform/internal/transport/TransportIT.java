package dz.dnd.erp.platform.internal.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.dnd.erp.platform.PlatformIntegrationTest;
import dz.dnd.erp.platform.internal.config.ConfigurationService;
import dz.dnd.erp.platform.internal.iam.RoleService;
import dz.dnd.erp.testsupport.Requirement;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class TransportIT extends PlatformIntegrationTest {

  @Autowired
  TransportService transport;
  @Autowired
  ConfigurationService config;
  @Autowired
  RoleService roles;

  @Test
  @Requirement({"EXT-0430", "EXT-0431", "EXT-0432"})
  @Requirement(value = {"DSI-162", "EXT-0428"}, partial = true)
  @SuppressWarnings("unchecked")
  void signedPackageShowsADiffAndRefusesTampering() {
    // The transporting administrator holds both functional and security rights.
    users.as(unique("sec"), "SECURITY_ADMIN");
    String role = "TRANSPORT_" + unique("T").replace("-", "").toUpperCase();
    roles.create(new RoleService.RoleCommand(role, "Transport", null, null, false, true,
        java.util.Set.of("platform:transport:*", "platform:parameter:*", "platform:workflow:*", "platform:role:*",
            "platform:sod:*")));
    users.as(unique("tr"), role);
    String key = unique("transport.test");
    config.setParameter(key, null, "INTEGER", "10", LocalDate.of(2026, 1, 1), "test");
    Map<String, Object> pkg = transport.exportPackage("2026.11.1");
    assertThat(pkg).containsKeys("signature", "sha256", "content");
    assertThat(transport.diff(pkg)).as("same environment").isEmpty();

    // Simulate the target environment having a different value: the diff shows it.
    config.setParameter(key, null, "INTEGER", "20", LocalDate.of(2026, 1, 1), "test");
    assertThat(transport.diff(pkg)).anySatisfy(c -> {
      assertThat(c.section()).isEqualTo("parameters");
      assertThat(c.kind()).isEqualTo("CHANGED");
    });
    transport.apply(pkg);
    assertThat(config.get(key, null, LocalDate.of(2026, 6, 1))).contains("10");

    Map<String, Object> tampered = new LinkedHashMap<>(pkg);
    Map<String, Object> content = new LinkedHashMap<>((Map<String, Object>) pkg.get("content"));
    content.put("parameters", Map.of());
    tampered.put("content", content);
    assertThatThrownBy(() -> transport.diff(tampered)).hasMessage("TRANSPORT_SIGNATURE_INVALID");
  }
}
