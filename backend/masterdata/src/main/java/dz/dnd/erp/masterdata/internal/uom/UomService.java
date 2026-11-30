package dz.dnd.erp.masterdata.internal.uom;

import dz.dnd.erp.platform.api.AccessControl;
import dz.dnd.erp.platform.api.AuditTrail;
import dz.dnd.erp.platform.api.BusinessException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Units and conversions: item-specific factors take precedence over global ones; inverses are derived. */
@Service
@Transactional
public class UomService {

  private final UomRepository uoms;
  private final UomConversionRepository conversions;
  private final AccessControl access;
  private final AuditTrail audit;

  UomService(UomRepository uoms, UomConversionRepository conversions, AccessControl access, AuditTrail audit) {
    this.uoms = uoms;
    this.conversions = conversions;
    this.access = access;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<Uom> list() {
    return uoms.findAllByOrderByCode();
  }

  public boolean exists(String code) {
    return uoms.findByCode(code).isPresent();
  }

  public Uom create(String code, String nameFr, String nameAr, String nameEn, String kind, int decimals) {
    access.require("masterdata:uom:create");
    if (exists(code)) {
      throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT, "DUPLICATE_CODE", code);
    }
    Uom uom = uoms.save(new Uom(code, nameFr, nameAr, nameEn, kind, decimals));
    audit.record("masterdata", "Uom", code, "CREATE", null, Map.of("kind", kind));
    return uom;
  }

  public UomConversion saveConversion(String from, String to, BigDecimal factor, UUID itemId) {
    access.require("masterdata:uom:update");
    if (factor == null || factor.signum() <= 0) {
      throw new BusinessException("UOM_FACTOR_INVALID", factor);
    }
    UomConversion conversion = (itemId == null ? conversions.findByItemIdIsNull() : conversions.findByItemId(itemId))
        .stream().filter(c -> c.getFromUom().equals(from) && c.getToUom().equals(to)).findFirst()
        .orElse(null);
    if (conversion == null) {
      conversion = conversions.save(new UomConversion(from, to, factor, itemId));
    } else {
      conversion.setFactor(factor);
    }
    audit.record("masterdata", "UomConversion", from + "->" + to + (itemId == null ? "" : "@" + itemId), "SAVE",
        null, Map.of("factor", factor.toPlainString()));
    return conversion;
  }

  @Transactional(readOnly = true)
  public List<UomConversion> conversions(UUID itemId) {
    List<UomConversion> all = new ArrayList<>(conversions.findByItemIdIsNull());
    if (itemId != null) {
      all.addAll(conversions.findByItemId(itemId));
    }
    return all;
  }

  /** Converts using item factors first, then global factors, then inverses (one hop). */
  @Transactional(readOnly = true)
  public BigDecimal convert(UUID itemId, BigDecimal quantity, String from, String to) {
    if (from.equals(to)) {
      return quantity;
    }
    Optional<BigDecimal> factor = factor(itemId == null ? List.of() : conversions.findByItemId(itemId), from, to)
        .or(() -> factor(conversions.findByItemIdIsNull(), from, to));
    return factor.map(f -> quantity.multiply(f).setScale(3, RoundingMode.HALF_UP))
        .orElseThrow(() -> new BusinessException("UOM_CONVERSION_MISSING", from, to));
  }

  private static Optional<BigDecimal> factor(List<UomConversion> list, String from, String to) {
    for (UomConversion c : list) {
      if (c.getFromUom().equals(from) && c.getToUom().equals(to)) {
        return Optional.of(c.getFactor());
      }
    }
    for (UomConversion c : list) {
      if (c.getFromUom().equals(to) && c.getToUom().equals(from)) {
        return Optional.of(BigDecimal.ONE.divide(c.getFactor(), MathContext.DECIMAL128));
      }
    }
    return Optional.empty();
  }
}
