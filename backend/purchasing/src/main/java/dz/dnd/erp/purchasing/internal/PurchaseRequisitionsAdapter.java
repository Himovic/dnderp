package dz.dnd.erp.purchasing.internal;

import dz.dnd.erp.platform.api.Notifications;
import dz.dnd.erp.purchasing.PurchaseRequisitions;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link PurchaseRequisitions}: draft requisitions proposed by other modules, the buyers being notified. */
@Service
@Transactional
class PurchaseRequisitionsAdapter implements PurchaseRequisitions {

  private final RequisitionService requisitions;
  private final Notifications notifications;
  private final JdbcTemplate jdbc;

  PurchaseRequisitionsAdapter(RequisitionService requisitions, Notifications notifications, JdbcTemplate jdbc) {
    this.requisitions = requisitions;
    this.notifications = notifications;
    this.jdbc = jdbc;
  }

  @Override
  public UUID propose(UUID companyId, String costCenter, String description, String justification, List<Line> lines) {
    UUID id = requisitions.propose(companyId, new RequisitionService.RequisitionCommand(costCenter,
        LocalDate.now().plusDays(7), description, justification, lines.stream().map(l ->
            new RequisitionService.LineCommand(l.itemId(), l.description(), l.specifications(), l.qtyPrimary(), null,
                l.estimatedPrice())).toList()));
    notifications.notifyRole("BUYER", "PURCHASING", "Demande d’achat proposée : " + description, justification,
        "/purchasing/requisitions/" + id);
    return id;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String[]> numberAndStatus(UUID requisitionId) {
    return jdbc.query("SELECT number, status FROM purchasing.requisition WHERE id = ?", (rs, i) -> new String[] {
        rs.getString("number"), rs.getString("status")}, requisitionId).stream().findFirst();
  }
}
