package ma.badr.conciergerie.directory.internal;

import java.util.List;
import java.util.UUID;
import ma.badr.conciergerie.directory.api.PropertyStatus;
import org.springframework.data.jpa.repository.JpaRepository;

interface PropertyRepository extends JpaRepository<Property, UUID> {

    List<Property> findByStatusOrderByNameAsc(PropertyStatus status);

    List<Property> findByOwnerIdOrderByNameAsc(UUID ownerId);
}
