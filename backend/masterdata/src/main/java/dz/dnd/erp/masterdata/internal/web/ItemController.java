package dz.dnd.erp.masterdata.internal.web;

import dz.dnd.erp.masterdata.DualQuantity;
import dz.dnd.erp.masterdata.internal.item.Item;
import dz.dnd.erp.masterdata.internal.item.ItemFamily;
import dz.dnd.erp.masterdata.internal.item.ItemPackaging;
import dz.dnd.erp.masterdata.internal.item.ItemService;
import dz.dnd.erp.masterdata.internal.uom.Uom;
import dz.dnd.erp.masterdata.internal.uom.UomConversion;
import dz.dnd.erp.masterdata.internal.uom.UomService;
import dz.dnd.erp.platform.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/masterdata")
@Tag(name = "Master data - Items and units")
class ItemController {

  record UomDto(String code, String nameFr, String nameAr, String nameEn, String kind, int decimals) {
    static UomDto of(Uom u) {
      return new UomDto(u.getCode(), u.getNameFr(), u.getNameAr(), u.getNameEn(), u.getKind(), u.getDecimals());
    }
  }

  record ConversionDto(String fromUom, String toUom, BigDecimal factor, UUID itemId) {
    static ConversionDto of(UomConversion c) {
      return new ConversionDto(c.getFromUom(), c.getToUom(), c.getFactor(), c.getItemId());
    }
  }

  record FamilyCommand(UUID companyId, String parentCode, String code, String nameFr, String nameAr) {
  }

  record FamilyDto(UUID id, UUID parentId, String code, String nameFr, String nameAr, String path, int depth) {
    static FamilyDto of(ItemFamily f) {
      return new FamilyDto(f.getId(), f.getParentId(), f.getCode(), f.getNameFr(), f.getNameAr(), f.getPath(),
          f.getDepth());
    }
  }

  record PackagingDto(int level, String name, BigDecimal quantityPerParent, String uom, String gtin) {
  }

  record ItemCommand(UUID companyId, String code, Item.Attributes attributes, List<PackagingDto> packagings,
      List<String> gtins) {
  }

  record ItemDto(UUID id, UUID companyId, String code, Item.Attributes attributes, String status, String createdBy,
      String validatedBy, Instant validatedAt, String blockReason, List<PackagingDto> packagings, List<String> gtins,
      long version) {
  }

  record ReasonCommand(String reason) {
  }

  record DualQuantityCheck(BigDecimal primary, BigDecimal secondary) {
  }

  private final ItemService items;
  private final UomService uoms;

  ItemController(ItemService items, UomService uoms) {
    this.items = items;
    this.uoms = uoms;
  }

  @GetMapping("/uoms")
  List<UomDto> uoms() {
    return uoms.list().stream().map(UomDto::of).toList();
  }

  @PostMapping("/uoms")
  @ResponseStatus(HttpStatus.CREATED)
  UomDto createUom(@RequestBody UomDto cmd) {
    return UomDto.of(uoms.create(cmd.code(), cmd.nameFr(), cmd.nameAr(), cmd.nameEn(), cmd.kind(), cmd.decimals()));
  }

  @GetMapping("/uom-conversions")
  List<ConversionDto> conversions(@RequestParam(required = false) UUID itemId) {
    return uoms.conversions(itemId).stream().map(ConversionDto::of).toList();
  }

  @PutMapping("/uom-conversions")
  ConversionDto saveConversion(@RequestBody ConversionDto cmd) {
    return ConversionDto.of(uoms.saveConversion(cmd.fromUom(), cmd.toUom(), cmd.factor(), cmd.itemId()));
  }

  @GetMapping("/families")
  List<FamilyDto> families(@RequestParam UUID companyId) {
    return items.familyTree(companyId).stream().map(FamilyDto::of).toList();
  }

  @PostMapping("/families")
  @ResponseStatus(HttpStatus.CREATED)
  FamilyDto createFamily(@RequestBody FamilyCommand cmd) {
    return FamilyDto.of(items.createFamily(cmd.companyId(), cmd.parentCode(), cmd.code(), cmd.nameFr(),
        cmd.nameAr()));
  }

  @GetMapping("/items")
  PageResponse<ItemDto> search(@RequestParam UUID companyId, @RequestParam(defaultValue = "") String q,
      @RequestParam(required = false) Item.Status status, @RequestParam(required = false) String family,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
      @RequestParam(defaultValue = "code") String sort) {
    return PageResponse.of(items.search(companyId, q, status, family,
        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 500), Sort.by(sort))), this::toDto);
  }

  @GetMapping("/items/{id}")
  ItemDto get(@PathVariable UUID id) {
    return toDto(items.get(id));
  }

  @PostMapping("/items")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create an item (DRAFT, unusable until validated by its data owner)")
  ItemDto create(@RequestBody ItemCommand cmd) {
    return toDto(items.create(cmd.companyId(), cmd.code(), cmd.attributes(), packagings(cmd.packagings()),
        cmd.gtins()));
  }

  @PutMapping("/items/{id}")
  ItemDto update(@PathVariable UUID id, @RequestBody ItemCommand cmd) {
    return toDto(items.update(id, cmd.attributes(), cmd.packagings() == null ? null : packagings(cmd.packagings())));
  }

  @GetMapping("/items/similar")
  @Operation(summary = "Possible duplicates by name similarity")
  List<ItemDto> similar(@RequestParam UUID companyId, @RequestParam String name,
      @RequestParam(required = false) UUID exclude) {
    return items.similar(companyId, name, exclude).stream().map(this::toDto).toList();
  }

  @PostMapping("/items/{id}/submit")
  ItemDto submit(@PathVariable UUID id) {
    return toDto(items.submit(id));
  }

  @PostMapping("/items/{id}/validate")
  @Operation(summary = "Data owner validation (creator cannot validate)")
  ItemDto validate(@PathVariable UUID id) {
    return toDto(items.validateItem(id));
  }

  @PostMapping("/items/{id}/reject")
  ItemDto reject(@PathVariable UUID id, @RequestBody ReasonCommand cmd) {
    return toDto(items.reject(id, cmd.reason()));
  }

  @PostMapping("/items/{id}/block")
  ItemDto block(@PathVariable UUID id, @RequestBody ReasonCommand cmd) {
    return toDto(items.block(id, cmd.reason()));
  }

  @PostMapping("/items/{id}/dual-quantity-check")
  @Operation(summary = "Check pieces + real weight against nominal weight and tolerance")
  DualQuantity checkDualQuantity(@PathVariable UUID id, @RequestBody DualQuantityCheck cmd) {
    return items.checkDualQuantity(id, new DualQuantity(cmd.primary(), cmd.secondary()));
  }

  @GetMapping("/items/{id}/convert")
  BigDecimal convert(@PathVariable UUID id, @RequestParam BigDecimal quantity, @RequestParam String from,
      @RequestParam String to) {
    return items.convert(id, quantity, from, to);
  }

  private static List<ItemPackaging> packagings(List<PackagingDto> list) {
    return list == null ? List.of() : list.stream()
        .map(p -> new ItemPackaging(p.level(), p.name(), p.quantityPerParent(), p.uom(), p.gtin())).toList();
  }

  private ItemDto toDto(Item i) {
    return new ItemDto(i.getId(), i.getCompanyId(), i.getCode(), new Item.Attributes(i.getNameFr(), i.getNameAr(),
        i.getFamilyId(), i.getItemType(), i.getStockUom(), i.getSalesUom(), i.getWeightUom(), i.isCatchWeight(),
        i.getNominalWeight(), i.getWeightTolerancePct(), i.getStorageCondition(), i.getTempMin(), i.getTempMax(),
        i.getShelfLifeDays(), i.getShelfLifeType(), i.isLotManaged(), i.getPickingPolicy(), i.getVatCode(),
        i.getAccountCategory()), i.getStatus().name(), i.getCreatedBy(), i.getValidatedBy(), i.getValidatedAt(),
        i.getBlockReason(), i.getPackagings().stream().map(p -> new PackagingDto(p.getLevelNo(), p.getName(),
            p.getQuantityPerParent(), p.getUom(), p.getGtin())).toList(),
        items.barcodesOf(i.getId()).stream().map(b -> b.getCode()).toList(), i.getVersion());
  }
}
