package dz.dnd.erp.platform.internal.console.web;

import dz.dnd.erp.platform.internal.console.ConsoleService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/console")
@Tag(name = "Platform - Technical console")
class ConsoleController {

  private final ConsoleService console;

  ConsoleController(ConsoleService console) {
    this.console = console;
  }

  @GetMapping("/status")
  Map<String, Object> status() {
    return console.status();
  }

  @PostMapping("/jobs/{name}/run")
  Map<String, Object> run(@PathVariable String name) {
    return console.runJob(name);
  }

  @GetMapping("/jobs/{name}/runs")
  List<Map<String, Object>> runs(@PathVariable String name) {
    return console.jobRuns(name);
  }

  @GetMapping("/exports")
  java.util.Set<String> exports() {
    return console.adminExports();
  }

  @GetMapping(value = "/exports/{kind}", produces = "text/csv")
  org.springframework.http.ResponseEntity<byte[]> export(@PathVariable String kind) {
    return org.springframework.http.ResponseEntity.ok().header("Content-Disposition",
        "attachment; filename=\"admin-" + kind.replaceAll("[^a-z-]", "") + ".csv\"").body(console.adminExport(kind));
  }

  @PostMapping("/events/republish")
  Map<String, Object> republish() {
    return console.republishEvents();
  }
}
