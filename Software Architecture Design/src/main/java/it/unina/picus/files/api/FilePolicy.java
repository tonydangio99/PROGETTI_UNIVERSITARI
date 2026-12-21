package it.unina.picus.files.api;

import java.util.Set;

/**
 * Politica di validazione per tipo di file e dimensione massima (ADR-031).
 */
public enum FilePolicy {

    // 10 MB = 10_000_000 byte: the limit in the acceptance criteria (ADR-031), so a
    // file of e.g. 10.2 MB is rejected here and named in the error message.
    ATTACHMENT(
            10_000_000L,
            Set.of(
                    "application/pdf",
                    "image/png",
                    "image/jpeg",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.oasis.opendocument.text"
            )
    ),
    PROFILE_PHOTO(
            2L * 1024 * 1024,
            Set.of("image/png", "image/jpeg")
    ),
    EXPORT(
            20L * 1024 * 1024,
            Set.of(
                    "text/csv",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            )
    );

    private final long maxBytes;
    private final Set<String> allowedContentTypes;

    FilePolicy(long maxBytes, Set<String> allowedContentTypes) {
        this.maxBytes = maxBytes;
        this.allowedContentTypes = allowedContentTypes;
    }

    public long maxBytes() {
        return maxBytes;
    }

    public Set<String> allowedContentTypes() {
        return allowedContentTypes;
    }

    public boolean isAllowedContentType(String contentType) {
        return contentType != null && allowedContentTypes.contains(contentType);
    }
}
