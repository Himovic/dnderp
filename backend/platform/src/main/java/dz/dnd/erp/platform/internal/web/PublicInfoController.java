package dz.dnd.erp.platform.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/public")
@Tag(name = "Platform - Public")
class PublicInfoController {

  /** Public information used by the login page (no authentication). */
  record PublicInfo(String product, String version, List<String> languages, String defaultLanguage,
      String referenceCurrency, String timezone, String environment, String commit, java.time.Instant buildTime) {
  }

  private final ObjectProvider<BuildProperties> build;
  private final String environment;
  private final String commit;

  PublicInfoController(ObjectProvider<BuildProperties> build,
      @org.springframework.beans.factory.annotation.Value("${erp.environment:DEV}") String environment,
      @org.springframework.beans.factory.annotation.Value("${erp.build.commit:}") String commit) {
    this.build = build;
    this.environment = environment.trim().toUpperCase(java.util.Locale.ROOT);
    this.commit = commit.isBlank() ? null : commit;
  }

  @GetMapping("/info")
  @Operation(summary = "Product name, version, environment and supported languages")
  PublicInfo info() {
    BuildProperties props = build.getIfAvailable();
    return new PublicInfo("D&D ERP", props != null ? props.getVersion() : "dev",
        List.of("fr", "ar", "en"), "fr", "DZD", "Africa/Algiers", environment, commit,
        props != null ? props.getTime() : null);
  }
}
