package dz.dnd.erp.ai;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** Boots platform + BI + AI for the module's integration tests. */
@SpringBootApplication(scanBasePackages = "dz.dnd.erp")
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
public class AiTestApplication {
}
