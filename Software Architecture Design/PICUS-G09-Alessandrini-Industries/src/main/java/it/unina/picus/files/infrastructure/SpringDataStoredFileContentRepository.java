package it.unina.picus.files.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SpringDataStoredFileContentRepository extends JpaRepository<StoredFileContentEntity, UUID> {
}
