package ma.badr.conciergerie;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Base class for tests that need a database.
 *
 * <p>Real PostgreSQL, not H2. H2 does not support EXCLUDE constraints, so the
 * migrations would not even apply — and the constraint that makes overlapping
 * bookings impossible is the single most important rule in this system. A test
 * database that cannot express it is worse than useless: it would pass while
 * production fails.
 *
 * <p>One container is reused across the whole suite (static field, no
 * {@code @Container} annotation) so the suite stays fast.
 */
@SpringBootTest
@Testcontainers
@Tag("integration")
public abstract class IntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("conciergerie_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
