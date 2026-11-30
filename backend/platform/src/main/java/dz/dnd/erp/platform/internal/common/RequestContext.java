package dz.dnd.erp.platform.internal.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Captures request metadata (client IP) for the audit trail. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestContext extends OncePerRequestFilter {

  private static final ThreadLocal<String> CLIENT_IP = new ThreadLocal<>();

  public static String clientIp() {
    return CLIENT_IP.get();
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain chain) throws ServletException, IOException {
    CLIENT_IP.set(request.getRemoteAddr());
    try {
      chain.doFilter(request, response);
    } finally {
      CLIENT_IP.remove();
    }
  }
}
