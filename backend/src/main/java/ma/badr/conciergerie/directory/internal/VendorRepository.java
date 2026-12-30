package ma.badr.conciergerie.directory.internal;

import java.util.List;
import java.util.UUID;
import ma.badr.conciergerie.directory.api.VendorType;
import org.springframework.data.jpa.repository.JpaRepository;

interface VendorRepository extends JpaRepository<Vendor, UUID> {

    List<Vendor> findByActiveTrueOrderByNameAsc();

    List<Vendor> findByTypeAndActiveTrueOrderByNameAsc(VendorType type);
}
