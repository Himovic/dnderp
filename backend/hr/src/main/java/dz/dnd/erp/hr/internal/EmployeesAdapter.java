package dz.dnd.erp.hr.internal;

import dz.dnd.erp.hr.Employees;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link Employees} for payroll and expenses (no permission: callers check their own duties). */
@Service
@Transactional(readOnly = true)
class EmployeesAdapter implements Employees {

  private static final String SELECT = "SELECT e.*, u.code AS org_unit_code, u.cost_center, u.manager_username, "
      + "p.title AS position_title FROM hr.employee e JOIN hr.org_unit u ON u.id = e.org_unit_id JOIN hr.position p ON "
      + "p.id = e.position_id ";

  private final JdbcTemplate jdbc;
  private final TimeService time;

  EmployeesAdapter(JdbcTemplate jdbc, TimeService time) {
    this.jdbc = jdbc;
    this.time = time;
  }

  private List<EmployeeView> query(String where, Object... args) {
    return jdbc.query(SELECT + where, (rs, i) -> new EmployeeView(rs.getObject("id", UUID.class),
        rs.getObject("company_id", UUID.class), rs.getString("matricule"), rs.getString("first_name") + " "
            + rs.getString("last_name"), rs.getString("status"), rs.getObject("org_unit_id", UUID.class),
        rs.getString("org_unit_code"), rs.getString("cost_center"), rs.getString("manager_username"),
        rs.getString("position_title"), rs.getBigDecimal("base_salary"), rs.getObject("hire_date", LocalDate.class),
        rs.getObject("exit_date", LocalDate.class), rs.getString("username"), rs.getString("cnas_number"),
        rs.getString("bank_rib")), args);
  }

  @Override
  public Optional<EmployeeView> find(UUID employeeId) {
    return query("WHERE e.id = ?", employeeId).stream().findFirst();
  }

  @Override
  public Optional<EmployeeView> byUsername(UUID companyId, String username) {
    return query("WHERE e.company_id = ? AND e.username = ?", companyId, username).stream().findFirst();
  }

  @Override
  public List<EmployeeView> payable(UUID companyId, LocalDate month) {
    LocalDate first = month.withDayOfMonth(1);
    LocalDate last = month.withDayOfMonth(month.lengthOfMonth());
    return query("WHERE e.company_id = ? AND e.status IN ('ACTIVE', 'EXITING', 'EXITED') AND e.hire_date <= ? AND "
        + "(e.exit_date IS NULL OR e.exit_date >= ?) ORDER BY e.matricule", companyId, last, first);
  }

  @Override
  public BigDecimal unpaidDays(UUID employeeId, LocalDate month) {
    return time.unpaidDays(employeeId, month);
  }
}
