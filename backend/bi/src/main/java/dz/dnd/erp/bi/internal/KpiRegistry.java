package dz.dnd.erp.bi.internal;

import dz.dnd.erp.platform.api.BusinessException;
import dz.dnd.erp.platform.api.KpiProvider;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Every KPI published by the business modules, by code. */
@Component
public class KpiRegistry {

  record Entry(KpiProvider provider, KpiProvider.Definition definition) {
  }

  private final Map<String, Entry> entries = new LinkedHashMap<>();

  KpiRegistry(List<KpiProvider> providers) {
    for (KpiProvider p : providers) {
      for (KpiProvider.Definition d : p.definitions()) {
        if (entries.putIfAbsent(d.code(), new Entry(p, d)) != null) {
          throw new IllegalStateException("Duplicate KPI code " + d.code());
        }
      }
    }
  }

  public List<KpiProvider.Definition> definitions() {
    return entries.values().stream().map(Entry::definition).toList();
  }

  Entry entry(String code) {
    Entry e = entries.get(code);
    if (e == null) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "BI_KPI_UNKNOWN", code);
    }
    return e;
  }

  boolean known(String code) {
    return entries.containsKey(code);
  }
}
