package ma.badr.conciergerie.booking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import ma.badr.conciergerie.booking.api.BookingSource;
import ma.badr.conciergerie.booking.api.BookingStatus;
import ma.badr.conciergerie.booking.domain.BookingTransitions;
import ma.badr.conciergerie.shared.DateRange;
import ma.badr.conciergerie.shared.Money;

@Entity
@Table(name = "booking")
public class Booking {

    @Id
    private UUID id;

    @Column(name = "property_id", nullable = false)
    private UUID propertyId;

    @Column(name = "check_in", nullable = false)
    private LocalDate checkIn;

    @Column(name = "check_out", nullable = false)
    private LocalDate checkOut;

    @Column(name = "guest_name", nullable = false)
    private String guestName;

    @Column(name = "guest_phone")
    private String guestPhone;

    @Column(name = "guest_email")
    private String guestEmail;

    @Column(name = "guest_count", nullable = false)
    private int guestCount;

    @Column(name = "gross_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossAmount;

    @Column(name = "platform_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal platformFee;

    @Column(name = "cleaning_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal cleaningFee;

    // varchar(3), not char(3): PostgreSQL reports CHAR as "bpchar", which
    // Hibernate's schema validation will not reconcile with any declared
    // type. varchar stores ISO 4217 codes identically and validates cleanly.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private Money.Currency currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingSource source;

    @Column(name = "external_ref")
    private String externalRef;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status;

    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected Booking() {
        // for JPA
    }

    private Booking(UUID id, UUID propertyId, DateRange stay, String guestName,
                    String guestPhone, String guestEmail, int guestCount,
                    Money gross, Money platformFee, Money cleaningFee,
                    BookingSource source, String externalRef, String notes,
                    Instant createdAt) {
        this.id = id;
        this.propertyId = propertyId;
        this.checkIn = stay.start();
        this.checkOut = stay.end();
        this.guestName = guestName;
        this.guestPhone = guestPhone;
        this.guestEmail = guestEmail;
        this.guestCount = guestCount;
        this.grossAmount = gross.toDecimal();
        this.platformFee = platformFee.toDecimal();
        this.cleaningFee = cleaningFee.toDecimal();
        this.currency = gross.currency();
        this.source = source;
        this.externalRef = externalRef;
        this.notes = notes;
        this.status = BookingStatus.CONFIRMED;
        this.createdAt = createdAt;
    }

    public static Booking confirm(UUID propertyId, DateRange stay, String guestName,
                                  String guestPhone, String guestEmail, int guestCount,
                                  Money gross, Money platformFee, Money cleaningFee,
                                  BookingSource source, String externalRef, String notes,
                                  Instant now) {
        if (guestCount <= 0) {
            throw new IllegalArgumentException("guestCount must be positive");
        }
        if (platformFee.isGreaterThan(gross)) {
            throw new IllegalArgumentException("platform fee cannot exceed the gross amount");
        }
        if (cleaningFee.isGreaterThan(gross)) {
            throw new IllegalArgumentException("cleaning fee cannot exceed the gross amount");
        }
        if (gross.isNegative()) {
            throw new IllegalArgumentException("gross amount cannot be negative");
        }
        return new Booking(UUID.randomUUID(), propertyId, stay, guestName.trim(),
                guestPhone, guestEmail, guestCount, gross, platformFee, cleaningFee,
                source, externalRef, notes, now);
    }

    public UUID id() {
        return id;
    }

    public UUID propertyId() {
        return propertyId;
    }

    public DateRange stay() {
        return DateRange.of(checkIn, checkOut);
    }

    public LocalDate checkIn() {
        return checkIn;
    }

    public LocalDate checkOut() {
        return checkOut;
    }

    public long nights() {
        return stay().nights();
    }

    public String guestName() {
        return guestName;
    }

    public String guestPhone() {
        return guestPhone;
    }

    public String guestEmail() {
        return guestEmail;
    }

    public int guestCount() {
        return guestCount;
    }

    public Money gross() {
        return Money.of(grossAmount, currency);
    }

    public Money platformFee() {
        return Money.of(platformFee, currency);
    }

    public Money cleaningFee() {
        return Money.of(cleaningFee, currency);
    }

    public BookingSource source() {
        return source;
    }

    public String externalRef() {
        return externalRef;
    }

    public BookingStatus status() {
        return status;
    }

    public String notes() {
        return notes;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant cancelledAt() {
        return cancelledAt;
    }

    public void checkInGuest() {
        BookingTransitions.require(status, BookingStatus.IN_PROGRESS);
        this.status = BookingStatus.IN_PROGRESS;
    }

    public void checkOutGuest() {
        BookingTransitions.require(status, BookingStatus.COMPLETED);
        this.status = BookingStatus.COMPLETED;
    }

    public void cancel(Instant now, String reason) {
        BookingTransitions.require(status, BookingStatus.CANCELLED);
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = now;
        this.notes = reason == null || reason.isBlank()
                ? notes
                : appendNote("Annulation : " + reason);
    }

    public void markNoShow(Instant now) {
        BookingTransitions.require(status, BookingStatus.NO_SHOW);
        this.status = BookingStatus.NO_SHOW;
        this.notes = appendNote("No-show constaté le " + now);
    }

    private String appendNote(String line) {
        return notes == null || notes.isBlank() ? line : notes + "\n" + line;
    }
}
