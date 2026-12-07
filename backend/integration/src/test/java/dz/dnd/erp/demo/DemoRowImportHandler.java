package dz.dnd.erp.demo;

import dz.dnd.erp.platform.api.ImportHandler;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Business handler of the tests: an import (hence an inbound interface) that refuses the code BAD. */
@Component
public class DemoRowImportHandler implements ImportHandler {

  public static final Set<String> PROCESSED = ConcurrentHashMap.newKeySet();
  public static final Map<String, Integer> CALLS = new ConcurrentHashMap<>();

  @Override
  public String objectType() {
    return "demo.row";
  }

  @Override
  public String requiredPermission() {
    return "integration:message:validate";
  }

  @Override
  public List<Column> columns() {
    return List.of(new Column("code", true, "Code"), new Column("label", false, "Libellé"));
  }

  @Override
  public RowOutcome process(Map<String, String> row, Context context) {
    String code = row.get("code");
    CALLS.merge(code, 1, Integer::sum);
    if (code.startsWith("BAD")) {
      throw new RowRejected("code", "code refusé : " + code);
    }
    return PROCESSED.add(code) ? RowOutcome.CREATED : RowOutcome.UNCHANGED;
  }
}
