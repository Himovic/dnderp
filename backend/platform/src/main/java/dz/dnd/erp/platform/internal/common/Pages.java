package dz.dnd.erp.platform.internal.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Page request sanitising (page size is bounded per request, never the data volume). */
public final class Pages {

  public static final int MAX_PAGE_SIZE = 500;

  private Pages() {
  }

  public static Pageable of(int page, int size, Sort sort) {
    return PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE), sort);
  }
}
