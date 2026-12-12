package ma.badr.conciergerie.contract.api;

/** Who physically receives the rent. Only the closing line of the statement differs. */
public enum SettlementModel {

    /** The platform pays the owner; the operator invoices afterwards. */
    OWNER_COLLECTS,

    /** The operator receives and forwards the balance. Holding someone else's
     *  money carries accounting obligations — see SYSTEM-DESIGN.md §1. */
    OPERATOR_COLLECTS
}
