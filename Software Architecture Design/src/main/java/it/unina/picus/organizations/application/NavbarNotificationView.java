package it.unina.picus.organizations.application;

import java.time.LocalDateTime;

/**
 * One entry of the navbar bell dropdown: what happened, where to go for it and
 * when it happened (already converted to Europe/Rome by the source service).
 */
public record NavbarNotificationView(String text, String href, LocalDateTime occurredAt) {
}
