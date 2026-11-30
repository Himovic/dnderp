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
      String referenceCurrency, String timezone) {
  }

  private final ObjectProvider<BuildProperties> build;

  PublicInfoController(ObjectProvider<BuildProperties> build) {
    this.build = build;
  }

  @GetMapping("/info")
  @Operation(summary = "Product name, version and supported languages")
  PublicInfo info() {
    BuildProperties props = build.getIfAvailable();
    return new PublicInfo("D&D ERP", props != null ? props.getVersion() : "dev",
        List.of("fr", "ar", "en"), "fr", "DZD", "Africa/Algiers");
  }
}
