package dz.dnd.erp;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;
import org.springframework.scheduling.annotation.EnableAsync;

/** D&D ERP modular monolith: one Spring Modulith application module per business domain. */
@SpringBootApplication
@Modulithic(systemName = "D&D ERP", sharedModules = "platform")
@EnableAsync
public class ErpApplication {

  public static void main(String[] args) {
    // All instants are stored in UTC; business dates are interpreted in the company time zone.
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    SpringApplication.run(ErpApplication.class, args);
  }
}
