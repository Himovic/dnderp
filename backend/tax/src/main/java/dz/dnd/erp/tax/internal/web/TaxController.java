package dz.dnd.erp.tax.internal.web;

import dz.dnd.erp.finance.Ledger;
import dz.dnd.erp.tax.TaxEngine;
import dz.dnd.erp.tax.internal.TaxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tax")
@Tag(name = "Tax")
class TaxController {

  record DefinitionCommand(String kind, String labelFr, String labelAr, String accountNumber, boolean active,
      String note) {
  }

  record RateCommand(LocalDate validFrom, BigDecimal rate, String brackets, BigDecimal minimum, BigDecimal maximum,
      boolean marginal, String legalReference) {
  }

  private final TaxService service;

  TaxController(TaxService service) {
    this.service = service;
  }

  @GetMapping("/definitions")
  List<Map<String, Object>> definitions() {
    return service.definitions();
  }

  @PutMapping("/definitions/{code}")
  @Operation(summary = "Add, change or deactivate a tax without code change")
  void define(@PathVariable String code, @RequestBody DefinitionCommand cmd) {
    service.defineTax(code, cmd.kind(), cmd.labelFr(), cmd.labelAr(), cmd.accountNumber(), cmd.active(), cmd.note());
  }

  @PostMapping("/definitions/{code}/rates")
  void addRate(@PathVariable String code, @RequestBody RateCommand cmd) {
    service.addRate(code, cmd.validFrom(), cmd.rate(), cmd.brackets(), cmd.minimum(), cmd.maximum(), cmd.marginal(),
        cmd.legalReference());
  }

  @GetMapping("/compute")
  BigDecimal compute(@RequestParam String code, @RequestParam BigDecimal base, @RequestParam LocalDate date) {
    return service.compute(code, base, date);
  }

  @GetMapping("/vat")
  TaxEngine.VatSplit vat(@RequestParam String code, @RequestParam BigDecimal net, @RequestParam LocalDate date) {
    return service.vatOnNet(code, net, date);
  }

  @PostMapping("/g50")
  @Operation(summary = "G50 preparatory statement of a month")
  Map<String, Object> g50(@RequestParam UUID companyId, @RequestParam LocalDate month) {
    return service.prepareG50(companyId, month.withDayOfMonth(1));
  }

  @PostMapping("/g50/settle")
  Ledger.PostedEntry settle(@RequestParam UUID companyId, @RequestParam LocalDate month) {
    return service.settleVat(companyId, month.withDayOfMonth(1));
  }
}
