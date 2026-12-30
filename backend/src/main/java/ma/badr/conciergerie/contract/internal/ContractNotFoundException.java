package ma.badr.conciergerie.contract.internal;

import java.time.LocalDate;
import java.util.UUID;

public class ContractNotFoundException extends RuntimeException {
    public ContractNotFoundException(UUID propertyId, LocalDate on) {
        super("No active contract for property %s on %s".formatted(propertyId, on));
    }
}
