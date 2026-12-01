package dz.dnd.erp.production;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Production API for planning: active BOMs, routing load and open orders; creation of firm orders. */
public interface ProductionPlans {

  record BomView(UUID id, UUID itemId, String kind, BigDecimal baseQty, List<Component> inputs,
      List<Operation> operations) {
  }

  record Component(UUID itemId, BigDecimal qtyPerBase) {
  }

  record Operation(UUID workcenterId, String workcenterCode, BigDecimal minutesPerBase, BigDecimal hoursPerDay) {
  }

  record OpenOrder(UUID id, String number, UUID itemId, BigDecimal qtyPlanned, LocalDate plannedStart,
      String status) {
  }

  /** Active BOM producing the item (assembly) or cutting it (disassembly input). */
  Optional<BomView> activeBomFor(UUID companyId, UUID itemId);

  List<OpenOrder> openOrders(UUID companyId);

  /** Moves the planned dates of an order not started yet (finite-capacity scheduling). */
  void reschedule(UUID orderId, LocalDate start, LocalDate end);

  /** Firm production order from a validated planned order; the caller checks its permissions. */
  UUID createFromPlan(UUID companyId, UUID bomId, BigDecimal qty, LocalDate start, String source);
}
