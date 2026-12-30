package ma.badr.conciergerie.finance.api;

/** Who actually spent the money, which is not the same as who bears it. */
public enum PaidBy {
    /** The operator advanced it and is reimbursed from the owner's net. */
    OPERATOR,

    /** The owner paid directly. Shown in the statement, never deducted. */
    OWNER
}
