package it.unina.picus.files.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "stored_file_contents")
public class StoredFileContentEntity {

    @Id
    private UUID fileId;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] data;

    protected StoredFileContentEntity() {
    }

    public StoredFileContentEntity(UUID fileId, byte[] data) {
        this.fileId = fileId;
        this.data = data;
    }

    public UUID getFileId() {
        return fileId;
    }

    public byte[] getData() {
        return data;
    }
}
