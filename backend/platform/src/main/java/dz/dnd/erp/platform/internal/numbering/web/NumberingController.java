package dz.dnd.erp.platform.internal.numbering.web;

import dz.dnd.erp.platform.internal.numbering.NumberingFormat;
import dz.dnd.erp.platform.internal.numbering.NumberingServiceImpl;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/companies/{companyId}/numbering")
@Tag(name = "Platform - Numbering")
class NumberingController {

  record FormatDto(String documentType, String pattern, String resetPolicy, boolean perSite, boolean gapless) {
    static FormatDto of(NumberingFormat f) {
      return new FormatDto(f.getDocumentType(), f.getPattern(), f.getResetPolicy(), f.isPerSite(), f.isGapless());
    }
  }

  private final NumberingServiceImpl service;

  NumberingController(NumberingServiceImpl service) {
    this.service = service;
  }

  @GetMapping
  List<FormatDto> list(@PathVariable UUID companyId) {
    return service.list(companyId).stream().map(FormatDto::of).toList();
  }

  @PutMapping("/{documentType}")
  FormatDto save(@PathVariable UUID companyId, @PathVariable String documentType, @RequestBody FormatDto cmd) {
    return FormatDto.of(service.save(companyId, documentType, cmd.pattern(),
        cmd.resetPolicy() == null ? "YEARLY" : cmd.resetPolicy(), cmd.perSite(), cmd.gapless()));
  }
}
