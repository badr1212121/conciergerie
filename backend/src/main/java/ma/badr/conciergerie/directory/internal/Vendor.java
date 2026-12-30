package ma.badr.conciergerie.directory.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.badr.conciergerie.directory.api.VendorType;

/**
 * Someone the operator pays: a cleaner, a plumber, a laundry.
 *
 * <p>{@code userId} stays null until a vendor needs to log in. A cleaner works
 * daily and eventually will; a plumber comes twice a year and never will.
 */
@Entity
@Table(name = "vendor")
public class Vendor {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VendorType type;

    @Column(nullable = false)
    private String phone;

    private String notes;

    /** The operator's own 1–5 judgement, not a guest rating. */
    private Integer rating;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Vendor() {
        // for JPA
    }

    private Vendor(UUID id, String name, VendorType type, String phone,
                   String notes, Instant createdAt) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.phone = phone;
        this.notes = notes;
        this.active = true;
        this.createdAt = createdAt;
    }

    public static Vendor create(String name, VendorType type, String phone,
                                String notes, Instant now) {
        return new Vendor(UUID.randomUUID(), name.trim(), type, phone.trim(),
                notes, now);
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public VendorType type() {
        return type;
    }

    public String phone() {
        return phone;
    }

    public String notes() {
        return notes;
    }

    public Integer rating() {
        return rating;
    }

    public boolean isActive() {
        return active;
    }

    public UUID userId() {
        return userId;
    }

    public void rate(int stars) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("rating must be between 1 and 5");
        }
        this.rating = stars;
    }

    /** Deactivated, not deleted — past expenses still point at them. */
    public void deactivate() {
        this.active = false;
    }

    public void reactivate() {
        this.active = true;
    }

    public void grantAccount(UUID userId) {
        this.userId = userId;
    }
}
