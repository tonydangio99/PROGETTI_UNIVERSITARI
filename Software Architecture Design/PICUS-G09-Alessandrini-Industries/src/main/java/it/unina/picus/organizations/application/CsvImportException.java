package it.unina.picus.organizations.application;

import java.util.Collections;
import java.util.List;

public class CsvImportException extends RuntimeException {

    private final List<String> rowErrors;

    public CsvImportException(String message) {
        super(message);
        this.rowErrors = List.of();
    }

    public CsvImportException(String message, List<String> rowErrors) {
        super(message);
        this.rowErrors = rowErrors == null ? List.of() : Collections.unmodifiableList(rowErrors);
    }

    public List<String> getRowErrors() {
        return rowErrors;
    }
}
