package ma.badr.conciergerie.booking.api;

public enum BookingSource {
    AIRBNB,
    BOOKING,
    /** Booked directly — no platform fee, and worth showing the owner. */
    DIRECT,
    OTHER
}
