package dz.dnd.erp.platform.internal.transport.web;

import dz.dnd.erp.platform.internal.transport.TransportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/transport")
@Tag(name = "Platform - Configuration transport")
class TransportController {

  private final TransportService service;

  TransportController(TransportService service) {
    this.service = service;
  }

  @GetMapping("/export")
  @Operation(summary = "Signed, versioned configuration package")
  Map<String, Object> export(@RequestParam String version) {
    return service.exportPackage(version);
  }

  @PostMapping("/diff")
  @Operation(summary = "Differences between a package and this environment (nothing applied)")
  List<TransportService.Change> diff(@RequestBody Map<String, Object> pkg) {
    return service.diff(pkg);
  }

  @PostMapping("/import")
  List<TransportService.Change> apply(@RequestBody Map<String, Object> pkg) {
    return service.apply(pkg);
  }
}
