package dz.dnd.erp.importtransit.internal.web;

import dz.dnd.erp.importtransit.internal.ImportFileService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/importtransit")
@Tag(name = "Import & transit", description = "Import files, shipments, documents, customs, landed costs")
class ImportController {

  private final ImportFileService imports;

  ImportController(ImportFileService imports) {
    this.imports = imports;
  }

  record DomiciliationCommand(String bank, String number, LocalDate date) {
  }

  record DocumentCommand(String docType, String reference, UUID documentId, LocalDate receivedAt) {
  }

  record ArrivalCommand(LocalDate arrivedAt) {
  }

  @GetMapping("/incoterms")
  List<Map<String, Object>> incoterms() {
    return imports.incoterms();
  }

  @GetMapping("/companies/{companyId}/files")
  PageResponse<Map<String, Object>> files(@PathVariable UUID companyId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return imports.list(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/files")
  Map<String, Object> create(@PathVariable UUID companyId, @RequestBody ImportFileService.FileCommand c) {
    return imports.get(imports.create(companyId, c));
  }

  @GetMapping("/files/{id}")
  Map<String, Object> file(@PathVariable UUID id) {
    return imports.get(id);
  }

  @PostMapping("/files/{id}/domiciliation")
  Map<String, Object> domiciliate(@PathVariable UUID id, @RequestBody DomiciliationCommand c) {
    imports.domiciliate(id, c.bank(), c.number(), c.date());
    return imports.get(id);
  }

  @PostMapping("/files/{id}/shipments")
  Map<String, Object> shipment(@PathVariable UUID id, @RequestBody ImportFileService.ShipmentCommand c) {
    imports.addShipment(id, c);
    return imports.get(id);
  }

  @PostMapping("/shipments/{id}/arrival")
  void arrival(@PathVariable UUID id, @RequestBody ArrivalCommand c) {
    imports.recordArrival(id, c.arrivedAt());
  }

  @PostMapping("/files/{id}/documents")
  Map<String, Object> document(@PathVariable UUID id, @RequestBody DocumentCommand c) {
    imports.addDocument(id, c.docType(), c.reference(), c.documentId(), c.receivedAt());
    return imports.get(id);
  }

  @Operation(summary = "Customs clearance (domiciliation and mandatory documents controlled)")
  @PostMapping("/files/{id}/clearance")
  Map<String, Object> clear(@PathVariable UUID id, @RequestBody ImportFileService.DeclarationCommand c) {
    imports.clear(id, c);
    return imports.get(id);
  }

  @PostMapping("/files/{id}/costs")
  Map<String, Object> cost(@PathVariable UUID id, @RequestBody ImportFileService.CostCommand c) {
    imports.addCost(id, c);
    return imports.get(id);
  }

  @GetMapping("/files/{id}/exchange-difference")
  Map<String, Object> exchange(@PathVariable UUID id,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return imports.exchangeDifference(id, date);
  }

  @Operation(summary = "Close the file: allocate and capitalise landed costs")
  @PostMapping("/files/{id}/close")
  Map<String, Object> close(@PathVariable UUID id) {
    return imports.close(id);
  }
}
