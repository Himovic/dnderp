package dz.dnd.erp.platform.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Configurable approval circuits. A business module starts an instance when a document is submitted
 * and listens to {@link WorkflowCompleted} to move the document to APPROVED / REJECTED.
 */
public interface WorkflowService {

  enum Status { PENDING, APPROVED, REJECTED, CANCELLED }

  record StartRequest(UUID companyId, String documentType, String documentId, String documentLabel,
      BigDecimal amount, Map<String, String> attributes) {
    public StartRequest {
      attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }
  }

  record TaskView(UUID taskId, int sequence, String stepName, String approverRole, String status,
      String decidedBy, String comment) {
  }

  record InstanceView(UUID instanceId, String documentType, String documentId, Status status,
      String initiator, List<TaskView> tasks) {
    public InstanceView {
      tasks = List.copyOf(tasks);
    }
  }

  /**
   * Starts the active circuit for the document type. If no step applies (e.g. amount below every
   * threshold) the instance is approved immediately and {@link WorkflowCompleted} is published.
   */
  InstanceView start(StartRequest request);

  Optional<InstanceView> find(String documentType, String documentId);

  void cancel(String documentType, String documentId, String reason);
}
