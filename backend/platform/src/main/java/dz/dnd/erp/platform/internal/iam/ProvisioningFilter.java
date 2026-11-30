package dz.dnd.erp.platform.internal.iam;

import dz.dnd.erp.platform.api.CurrentUserProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Ensures every authenticated API caller has an ERP account (runs after the security chain). */
@Component
class ProvisioningFilter extends OncePerRequestFilter {

  private static final Logger LOG = LoggerFactory.getLogger(ProvisioningFilter.class);

  private final CurrentUserProvider users;
  private final UserService userService;

  ProvisioningFilter(CurrentUserProvider users, UserService userService) {
    this.users = users;
    this.userService = userService;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    users.current().ifPresent(user -> {
      try {
        userService.provision(user);
      } catch (DataIntegrityViolationException e) {
        LOG.debug("Concurrent provisioning of {}", user.username());
      }
    });
    chain.doFilter(request, response);
  }
}
