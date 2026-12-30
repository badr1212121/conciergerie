package ma.badr.conciergerie.contract.api;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** The contract module's public interface. */
public interface ContractQueryApi {

    /** The terms in force for a property on a date, if any mandate covers it. */
    Optional<ContractTerms> termsFor(UUID propertyId, LocalDate on);
}
