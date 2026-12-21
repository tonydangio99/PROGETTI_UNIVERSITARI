package it.unina.picus.communications.web;

import it.unina.picus.communications.application.CommunicationService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.nio.charset.StandardCharsets;

/**
 * Controller lato OPT e Operatore (US #25 inbox + US #34 apertura con registrazione automatica lettura).
 */
@Controller
@RequestMapping("/comunicazioni")
@PreAuthorize("hasAnyRole('OPT', 'OPERATORE')")
public class InboxController {

    private final CommunicationService communicationService;

    public InboxController(CommunicationService communicationService) {
        this.communicationService = communicationService;
    }

    @GetMapping
    public String inbox(Model model) {
        model.addAttribute("communications", communicationService.getInboxForCurrentUser());
        return "communications/inbox";
    }

    /**
     * The id is read as a String so that a malformed id gives the same 404 as a missing one (ADR-012),
     * instead of the 400 that Spring returns when it cannot convert a UUID path variable.
     */
    @GetMapping("/{id}")
    public String open(@PathVariable String id, Model model) {
        model.addAttribute("item", communicationService.open(id));
        // UnreadCountAdvice runs before this method, so its count still includes the message just read.
        // Recount after markRead so the badge on this page is already decremented (US#25).
        model.addAttribute("unreadCount", communicationService.countUnreadForCurrentUser());
        return "communications/inbox-detail";
    }

    @GetMapping("/{id}/allegati/{fileId}")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable String id, @PathVariable String fileId) {
        CommunicationService.AttachmentContent attachment = communicationService.openAttachmentForRecipient(id, fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(attachment.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.filename(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(attachment.data());
    }
}
