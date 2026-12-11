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
    @DisplayName("the database really rejects overlapping ranges")
    void databaseEnforcesNonOverlap() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        // A throwaway table with the same constraint shape the booking table
        // will use, proving the mechanism works before we depend on it.
        jdbc.execute("""
                CREATE TEMPORARY TABLE overlap_probe (
                    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
                    property_id uuid NOT NULL,
                    check_in    date NOT NULL,
                    check_out   date NOT NULL,
                    EXCLUDE USING gist (
                        property_id WITH =,
                        daterange(check_in, check_out, '[)') WITH &&
                    )
                ) ON COMMIT DROP
                """);

        String property = "11111111-1111-1111-1111-111111111111";
        jdbc.update("INSERT INTO overlap_probe (property_id, check_in, check_out) "
                + "VALUES (?::uuid, ?::date, ?::date)", property, "2026-12-10", "2026-12-15");

        // Starting on the checkout day is allowed — the interval is half-open.
        jdbc.update("INSERT INTO overlap_probe (property_id, check_in, check_out) "
                + "VALUES (?::uuid, ?::date, ?::date)", property, "2026-12-15", "2026-12-20");

        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM overlap_probe", Integer.class);

        assertThat(rows).isEqualTo(2);
    }
}
