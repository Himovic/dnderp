package dz.dnd.erp.integration;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** Boots platform + integration (and the demo business handler of the tests). */
@SpringBootApplication(scanBasePackages = "dz.dnd.erp")
@EntityScan("dz.dnd.erp")
@EnableJpaRepositories("dz.dnd.erp")
public class IntegrationTestApplication {
}
