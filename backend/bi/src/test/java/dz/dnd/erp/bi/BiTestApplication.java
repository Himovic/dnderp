package dz.dnd.erp.bi;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** Boots platform + BI for the module's integration tests. */
@SpringBootApplication(scanBasePackages = "dz.dnd.erp")
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
public class BiTestApplication {
}
