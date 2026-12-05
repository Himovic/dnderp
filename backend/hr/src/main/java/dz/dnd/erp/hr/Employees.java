package dz.dnd.erp.hr;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** HR API for payroll and expenses: employees, their manager and cost centre, unpaid absence days. */
public interface Employees {

  record EmployeeView(UUID id, UUID companyId, String matricule, String fullName, String status, UUID orgUnitId,
      String orgUnitCode, String costCenter, String managerUsername, String positionTitle, BigDecimal baseSalary,
      LocalDate hireDate, LocalDate exitDate, String username, String cnasNumber, String bankRib) {
  }

  Optional<EmployeeView> find(UUID employeeId);

  Optional<EmployeeView> byUsername(UUID companyId, String username);

  /** Employees paid in the month: active at some point of the month (hired before its end, not exited before it). */
  List<EmployeeView> payable(UUID companyId, LocalDate month);

  /** Unpaid days (unpaid leave, unjustified absences) of an employee within the month. */
  BigDecimal unpaidDays(UUID employeeId, LocalDate month);
}
