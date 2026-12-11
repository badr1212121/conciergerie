package ma.badr.conciergerie.directory.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "owner")
public class Owner {

    @Id
    private UUID id;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String email;

    @Column(nullable = false)
    private String phone;

    private String city;

    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Owner() {
        // for JPA
    }

    private Owner(UUID id, String fullName, String phone, String email, String city,
                  String notes, Instant createdAt) {
        this.id = id;
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
        this.city = city;
        this.notes = notes;
        this.createdAt = createdAt;
    }

    public static Owner create(String fullName, String phone, String email, String city,
                               Instant now) {
        return new Owner(UUID.randomUUID(), fullName.trim(), phone.trim(), email, city,
                null, now);
    }

    public UUID id() {
        return id;
    }

    public String fullName() {
        return fullName;
    }

    public String email() {
        return email;
    }

    public String phone() {
        return phone;
    }

    public String city() {
        return city;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public void updateContact(String fullName, String phone, String email, String city) {
        this.fullName = fullName.trim();
        this.phone = phone.trim();
        this.email = email;
        this.city = city;
    }
}
