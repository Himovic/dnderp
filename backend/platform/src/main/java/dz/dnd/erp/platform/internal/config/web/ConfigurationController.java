package dz.dnd.erp.platform.internal.config.web;

import dz.dnd.erp.platform.internal.config.ConfigurationService;
import dz.dnd.erp.platform.internal.config.ControlRule;
import dz.dnd.erp.platform.internal.config.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Parameters and control rules")
class ConfigurationController {

  record ParameterDto(UUID id, String key, UUID companyId, String valueType, String value, LocalDate validFrom,
      String description) {
    static ParameterDto of(Parameter p) {
      return new ParameterDto(p.getId(), p.getKey(), p.getCompanyId(), p.getValueType(), p.getValue(),
          p.getValidFrom(), p.getDescription());
    }
  }

  record RuleDto(UUID id, String code, UUID companyId, String mode, BigDecimal threshold, String description) {
    static RuleDto of(ControlRule r) {
      return new RuleDto(r.getId(), r.getCode(), r.getCompanyId(), r.getMode(), r.getThreshold(),
          r.getDescription());
    }
  }

  record RuleCommand(String mode, BigDecimal threshold, String reason, UUID companyId) {
  }

  private final ConfigurationService service;

  ConfigurationController(ConfigurationService service) {
    this.service = service;
  }

  @GetMapping("/parameters")
  List<ParameterDto> parameters() {
    return service.listParameters().stream().map(ParameterDto::of).toList();
  }

  @PutMapping("/parameters/{key}")
  ParameterDto setParameter(@PathVariable String key, @RequestBody ParameterDto cmd) {
    return ParameterDto.of(service.setParameter(key, cmd.companyId(), cmd.valueType(), cmd.value(), cmd.validFrom(),
        cmd.description()));
  }

  @GetMapping("/control-rules")
  List<RuleDto> rules() {
    return service.listRules().stream().map(RuleDto::of).toList();
  }

  @PutMapping("/control-rules/{id}")
  RuleDto updateRule(@PathVariable UUID id, @RequestBody RuleCommand cmd) {
    return RuleDto.of(service.updateRule(id, cmd.mode(), cmd.threshold(), cmd.reason()));
  }

  @PostMapping("/control-rules/{code}/company-override")
  RuleDto override(@PathVariable String code, @RequestBody RuleCommand cmd) {
    return RuleDto.of(service.overrideForCompany(code, cmd.companyId(), cmd.mode(), cmd.threshold(), cmd.reason()));
  }
}
