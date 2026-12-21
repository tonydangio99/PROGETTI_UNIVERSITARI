package it.unina.picus.organizations.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

// No OrderByNameAsc and no existsByTaxCode* here on purpose (ADR-027): `name` and `taxCode`
// are stored encrypted with a random IV, so SQL can neither order by the clear name nor match
// a clear tax code. JpaRecipientRepository sorts and compares in memory, after decryption.
interface SpringDataRecipientRepository extends JpaRepository<RecipientEntity, UUID> {
    List<RecipientEntity> findByActiveTrue();
    List<RecipientEntity> findByActiveTrueAndOfferedMeasureIdsContains(UUID measureId);

    @Query("select r from RecipientEntity r join r.availabilities a where a.bookedByAssignmentId = :assignmentId")
    Optional<RecipientEntity> findByBookedAssignmentId(@Param("assignmentId") UUID assignmentId);
}
