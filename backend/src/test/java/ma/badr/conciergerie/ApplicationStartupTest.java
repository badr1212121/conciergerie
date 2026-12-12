package ma.badr.conciergerie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Phase 0 done-criterion: the application boots, Flyway applies, and the
 * database can actually do what the design depends on.
 */
class ApplicationStartupTest extends IntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void contextLoads() {
        assertThat(dataSource).isNotNull();
    }

    @Test
    @DisplayName("Flyway applied the migrations")
    void migrationsApplied() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success = true",
                Integer.class);

        assertThat(applied).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("btree_gist is available — EXCLUDE constraints are possible")
    void exclusionConstraintsAreSupported() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Integer present = jdbc.queryForObject(
                "SELECT count(*) FROM pg_extension WHERE extname = 'btree_gist'",
                Integer.class);

        assertThat(present)
                .as("without btree_gist, overlapping bookings cannot be prevented "
                        + "at the database level")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("an exclusion constraint can actually be created")
    void exclusionConstraintsCanBeCreated() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        // Proves the mechanism works on this database before anything
        // depends on it. The booking table's own constraint is asserted
        // where that table is introduced.
        jdbc.execute("""
                CREATE TABLE exclusion_probe (
                    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
                    property_id uuid NOT NULL,
                    starts_on   date NOT NULL,
                    ends_on     date NOT NULL,
                    EXCLUDE USING gist (
                        property_id WITH =,
                        daterange(starts_on, ends_on, '[)') WITH &&
                    )
                )
                """);

        try {
            String property = "11111111-1111-1111-1111-111111111111";
            jdbc.update("INSERT INTO exclusion_probe (property_id, starts_on, ends_on) "
                    + "VALUES (?::uuid, ?::date, ?::date)",
                    property, "2026-12-10", "2026-12-15");

            // Half-open: starting on the end date is not an overlap.
            jdbc.update("INSERT INTO exclusion_probe (property_id, starts_on, ends_on) "
                    + "VALUES (?::uuid, ?::date, ?::date)",
                    property, "2026-12-15", "2026-12-20");

            assertThatThrownBy(() ->
                    jdbc.update("INSERT INTO exclusion_probe (property_id, starts_on, ends_on) "
                            + "VALUES (?::uuid, ?::date, ?::date)",
                            property, "2026-12-12", "2026-12-17"))
                    .as("an overlapping range must be rejected by the database")
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("DROP TABLE exclusion_probe");
        }
    }
}
