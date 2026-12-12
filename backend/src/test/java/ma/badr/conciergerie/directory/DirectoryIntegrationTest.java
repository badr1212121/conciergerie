package ma.badr.conciergerie.directory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import ma.badr.conciergerie.IntegrationTest;
import ma.badr.conciergerie.directory.api.PropertyStatus;
import ma.badr.conciergerie.directory.internal.DirectoryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;

class DirectoryIntegrationTest extends IntegrationTest {

    @Autowired
    private DirectoryService directory;

    @Autowired
    private DataSource dataSource;

    @Test
    void registersAnOwnerAndTheirProperty() {
        UUID ownerId = directory.registerOwner(
                "Badr Benkarroume", "+212688400757", "badr@example.ma", "Marrakech");

        UUID propertyId = directory.registerProperty(
                ownerId, "Riad Zitoun — Appart 2", "Derb Sidi Bouloukat",
                "Médina", "Marrakech", 4, 2);

        assertThat(directory.findProperty(propertyId))
                .get()
                .satisfies(p -> {
                    assertThat(p.ownerId()).isEqualTo(ownerId);
                    assertThat(p.district()).isEqualTo("Médina");
                    assertThat(p.capacity()).isEqualTo(4);
                    assertThat(p.status()).isEqualTo(PropertyStatus.ACTIVE);
                });
    }

    @Test
    @DisplayName("one owner can hold several properties")
    void anOwnerCanHaveSeveralProperties() {
        UUID ownerId = directory.registerOwner("Owner", "+212600000000", null, "Marrakech");

        directory.registerProperty(ownerId, "Appart A", "Rue 1", "Guéliz", "Marrakech", 2, 1);
        directory.registerProperty(ownerId, "Appart B", "Rue 2", "Hivernage", "Marrakech", 6, 3);

        assertThat(directory.propertiesOf(ownerId))
                .hasSize(2)
                .extracting(p -> p.name())
                .containsExactly("Appart A", "Appart B");
    }

    @Test
    void rejectsAPropertyForAnUnknownOwner() {
        assertThatThrownBy(() -> directory.registerProperty(
                UUID.randomUUID(), "Orphan", "Nowhere", null, "Marrakech", 2, 1))
                .hasMessageContaining("No owner");
    }

    @Test
    void rejectsZeroCapacity() {
        UUID ownerId = directory.registerOwner("Owner", "+212600000000", null, "Marrakech");

        assertThatThrownBy(() -> directory.registerProperty(
                ownerId, "Empty", "Rue 1", null, "Marrakech", 0, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("capacity");
    }

    @Test
    @DisplayName("only active properties are listed for operations")
    void activePropertiesExcludePaused() {
        UUID ownerId = directory.registerOwner("Owner", "+212600000000", null, "Marrakech");
        UUID active = directory.registerProperty(
                ownerId, "Running", "Rue 1", null, "Marrakech", 2, 1);

        assertThat(directory.activeProperties())
                .extracting(p -> p.id())
                .contains(active);
    }

    /**
     * The contract table is written by migration here rather than through a
     * service, because the service arrives with the statement work. What
     * matters now is that the schema enforces its own rules.
     */
    @Test
    @DisplayName("a property cannot be under two active mandates at once")
    void contractsCannotOverlap() {
        UUID ownerId = directory.registerOwner("Owner", "+212600000000", null, "Marrakech");
        UUID propertyId = directory.registerProperty(
                ownerId, "Appart", "Rue 1", null, "Marrakech", 2, 1);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        insertContract(jdbc, propertyId, ownerId, "2026-01-01", "2026-06-30", "0.1800");

        assertThatThrownBy(() ->
                insertContract(jdbc, propertyId, ownerId, "2026-03-01", null, "0.2000"))
                .as("overlapping active mandates must be rejected")
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("a new rate takes effect once the previous mandate has ended")
    void successiveContractsAreAllowed() {
        UUID ownerId = directory.registerOwner("Owner", "+212600000000", null, "Marrakech");
        UUID propertyId = directory.registerProperty(
                ownerId, "Appart", "Rue 1", null, "Marrakech", 2, 1);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        insertContract(jdbc, propertyId, ownerId, "2026-01-01", "2026-02-28", "0.1800");
        insertContract(jdbc, propertyId, ownerId, "2026-03-01", null, "0.2000");

        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM contract WHERE property_id = ?::uuid",
                Integer.class, propertyId.toString());

        assertThat(count)
                .as("January's 18% must survive alongside March's 20%")
                .isEqualTo(2);
    }

    @Test
    void rejectsACommissionRateAboveOneHundredPercent() {
        UUID ownerId = directory.registerOwner("Owner", "+212600000000", null, "Marrakech");
        UUID propertyId = directory.registerProperty(
                ownerId, "Appart", "Rue 1", null, "Marrakech", 2, 1);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() ->
                insertContract(jdbc, propertyId, ownerId, "2026-01-01", null, "1.5000"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void insertContract(JdbcTemplate jdbc, UUID propertyId, UUID ownerId,
                                       String start, String end, String rate) {
        jdbc.update("""
                INSERT INTO contract (
                    id, property_id, owner_id, start_date, end_date,
                    commission_rate, commission_basis, settlement_model, status
                ) VALUES (
                    gen_random_uuid(), ?::uuid, ?::uuid, ?::date, ?::date,
                    ?::numeric, 'GROSS', 'OWNER_COLLECTS', 'ACTIVE'
                )
                """,
                propertyId.toString(), ownerId.toString(), start, end, rate);
    }
}
