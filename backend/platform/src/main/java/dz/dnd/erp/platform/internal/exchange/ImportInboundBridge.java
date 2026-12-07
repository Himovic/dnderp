package dz.dnd.erp.platform.internal.exchange;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.CurrentUserProvider;
import dz.dnd.erp.platform.api.ImportHandler;
import dz.dnd.erp.platform.api.InboundHandler;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Every generic import ({@link ImportHandler}) is also an inbound interface: handler key {@code import:<objectType>},
 * payload {@code {"rows": [{column: value, …}, …]}}. The message is atomic: one rejected row rejects the message,
 * which is replayed once corrected (the import handlers are idempotent on their natural key).
 */
@Component
class ImportInboundBridge implements InboundHandler {

  private static final String PREFIX = "import:";

  private final ImportService imports;
  private final ObjectMapper json;
  private final CurrentUserProvider users;

  ImportInboundBridge(ImportService imports, ObjectMapper json, CurrentUserProvider users) {
    this.imports = imports;
    this.json = json;
    this.users = users;
  }

  @Override
  public List<String> handlerKeys() {
    return imports.objectTypes().stream().map(t -> PREFIX + t).toList();
  }

  @Override
  public boolean supports(String handlerKey) {
    return handlerKey != null && handlerKey.startsWith(PREFIX)
        && imports.objectTypes().contains(handlerKey.substring(PREFIX.length()));
  }

  @Override
  public String requiredPermission(String handlerKey) {
    return imports.handler(handlerKey.substring(PREFIX.length())).requiredPermission();
  }

  @Override
  public String handle(String handlerKey, UUID companyId, String payloadJson) {
    ImportHandler handler = imports.handler(handlerKey.substring(PREFIX.length()));
    JsonNode rows;
    try {
      JsonNode root = json.readTree(payloadJson);
      rows = root.isArray() ? root : root.path("rows");
    } catch (JsonProcessingException e) {
      throw new BusinessException("INT_PAYLOAD_INVALID", e.getOriginalMessage());
    }
    if (!rows.isArray() || rows.isEmpty()) {
      throw new BusinessException("INT_PAYLOAD_INVALID", "rows");
    }
    String actor = users.current().map(u -> u.username()).orElse("system");
    ImportHandler.Context context = new ImportHandler.Context(companyId, false, actor);
    Map<String, Integer> outcomes = new LinkedHashMap<>();
    int index = 0;
    for (JsonNode r : rows) {
      index++;
      Map<String, String> row = new LinkedHashMap<>();
      r.fields().forEachRemaining(f -> row.put(f.getKey(), f.getValue().isNull() ? null : f.getValue().asText()));
      List<String> missing = handler.columns().stream().filter(ImportHandler.Column::required)
          .map(ImportHandler.Column::name).filter(c -> row.get(c) == null || row.get(c).isBlank()).toList();
      if (!missing.isEmpty()) {
        throw new BusinessException("INT_ROW_REJECTED", index, String.join(", ", missing), "required");
      }
      try {
        ImportHandler.RowOutcome outcome = handler.process(row, context);
        outcomes.merge(outcome.name(), 1, Integer::sum);
      } catch (ImportHandler.RowRejected e) {
        throw new BusinessException("INT_ROW_REJECTED", index, String.valueOf(e.getField()), e.getMessage());
      }
    }
    return handler.objectType() + " " + outcomes;
  }
}
