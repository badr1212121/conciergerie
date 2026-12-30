package ma.badr.conciergerie.finance.internal;

import java.util.UUID;

public class ExpenseNotFoundException extends RuntimeException {
    public ExpenseNotFoundException(UUID id) {
        super("No expense with id " + id);
    }
}
