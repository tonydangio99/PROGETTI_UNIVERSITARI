package it.unina.picus.files.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SpringDataStoredFileRepository extends JpaRepository<StoredFileEntity, UUID> {
}
