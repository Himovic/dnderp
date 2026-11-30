package dz.dnd.erp.platform.api;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Server-side paginated list (every list in D&D ERP is paginated, without upper limit on data). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

  public PageResponse {
    content = List.copyOf(content);
  }

  public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
    return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(),
        page.getSize(), page.getTotalElements(), page.getTotalPages());
  }
}
