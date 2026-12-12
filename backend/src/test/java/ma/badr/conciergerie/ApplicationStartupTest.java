package ma.badr.conciergerie;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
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
    @DisplayName("the booking table carries its exclusion constraint")
    void bookingHasTheOverlapConstraint() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        // The constraint's behaviour is exercised in
        // BookingOverlapIntegrationTest; here we only assert that the
        // migration actually created it, so a dropped constraint is caught
        // immediately rather than via a mysterious double booking.
        Integer present = jdbc.queryForObject("""
                SELECT count(*)
                FROM pg_constraint
                WHERE conname = 'booking_no_overlap'
                  AND contype = 'x'
                """, Integer.class);

        assertThat(present)
                .as("booking_no_overlap must exist as an exclusion constraint")
                .isEqualTo(1);
    }
}
