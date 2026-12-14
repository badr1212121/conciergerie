package ma.badr.conciergerie.contract.api;

/**
 * What the commission percentage applies to.
 *
 * <p>Worth roughly 2 900 DH a year across four properties, so it belongs in
 * the signed contract — the code records the decision, it does not make it.
 * See Guide Conciergerie p.11.
 */
public enum CommissionBasis {

    /** The full amount the guest paid. */
    GROSS,

    /** Gross minus what Airbnb or Booking deducted. */
    NET_OF_PLATFORM_FEE
}
