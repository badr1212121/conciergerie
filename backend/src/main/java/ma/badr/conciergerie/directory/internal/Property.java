package ma.badr.conciergerie.directory.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.badr.conciergerie.directory.api.PropertyStatus;

@Entity
@Table(name = "property")
public class Property {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String address;

    /** Guéliz, Médina, Hivernage — price and guest type differ by district. */
    private String district;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private int capacity;

    private Integer bedrooms;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PropertyStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Property() {
        // for JPA
    }

    private Property(UUID id, UUID ownerId, String name, String address, String district,
                     String city, int capacity, Integer bedrooms, Instant createdAt) {
        this.id = id;
        this.ownerId = ownerId;
        this.name = name;
        this.address = address;
        this.district = district;
        this.city = city;
        this.capacity = capacity;
        this.bedrooms = bedrooms;
        this.status = PropertyStatus.ACTIVE;
        this.createdAt = createdAt;
    }

    public static Property create(UUID ownerId, String name, String address, String district,
                                  String city, int capacity, Integer bedrooms, Instant now) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        return new Property(UUID.randomUUID(), ownerId, name.trim(), address.trim(),
                district, city, capacity, bedrooms, now);
    }

    public UUID id() {
        return id;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public String name() {
        return name;
    }

    public String address() {
        return address;
    }

    public String district() {
        return district;
    }

    public String city() {
        return city;
    }

    public int capacity() {
        return capacity;
    }

    public Integer bedrooms() {
        return bedrooms;
    }

    public PropertyStatus status() {
        return status;
    }

    public boolean isActive() {
        return status == PropertyStatus.ACTIVE;
    }

    /** Paused, not deleted — history is never erased. */
    public void pause() {
        this.status = PropertyStatus.PAUSED;
    }

    public void reactivate() {
        this.status = PropertyStatus.ACTIVE;
    }

    public void archive() {
        this.status = PropertyStatus.ARCHIVED;
    }
}
