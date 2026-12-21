package it.unina.picus.communications.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.communications.application.InvalidRecipientSelectionException;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.files.api.InvalidFileException;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * US#22 (send) and US#34 (sent list and receipts) for the Banco. Lives under /banco/ so that the single
 * BANCO-only rule of the SecurityFilterChain protects it (ADR-008).
 */
@Controller
@RequestMapping("/banco/comunicazioni")
@PreAuthorize("hasRole('BANCO')")
public class CommunicationController {

    static final String FORM_VIEW = "communications/new";
    static final String SUCCESS_MESSAGE = "Comunicazione inviata con successo";

    private final CommunicationService communicationService;

    public CommunicationController(CommunicationService communicationService) {
        this.communicationService = communicationService;
    }

    @GetMapping
    public String listSent(Model model) {
        model.addAttribute("communications", communicationService.getAllSentCommunications());
        return "communications/sent";
    }

    @GetMapping("/{id}")
    public String sentDetail(@PathVariable UUID id, Model model) {
        model.addAttribute("comm", communicationService.getSentCommunicationDetails(id));
        return "communications/sent-detail";
    }

    @GetMapping("/{id}/allegati/{fileId}")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable UUID id, @PathVariable UUID fileId) {
        CommunicationService.AttachmentContent attachment = communicationService.openAttachmentForBanco(id, fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(attachment.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.filename(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(attachment.data());
    }

    @GetMapping("/nuova")
    public String newForm(Model model) {
        model.addAttribute("form", new NewCommunicationForm());
        return showForm(model);
    }

    @PostMapping
    public String send(@Valid @ModelAttribute("form") NewCommunicationForm form, BindingResult errors,
                       @RequestParam(value = "attachments", required = false) List<MultipartFile> attachments,
                       Model model, RedirectAttributes redirect) {
        if (form.getMode() == SelectionMode.BY_MEASURE && form.getMeasureId() == null) {
            errors.rejectValue("measureId", "required", "Selezionare una misura");
        }
        if (form.getMode() == SelectionMode.SINGLE_USER && form.getRecipientId() == null) {
            errors.rejectValue("recipientId", "required", "Selezionare un destinatario");
        }
        if (form.getMode() == SelectionMode.SELECTED_USERS
                && (form.getRecipientIds() == null || form.getRecipientIds().isEmpty())) {
            errors.rejectValue("recipientIds", "required", "Selezionare almeno un destinatario");
        }
        if (errors.hasErrors()) {
            return showForm(model);
        }

        List<MultipartFile> nonEmptyFiles = attachments == null
                ? List.of()
                : attachments.stream().filter(f -> f != null && !f.isEmpty()).toList();

        try {
            List<CommunicationService.AttachmentUpload> uploads = new ArrayList<>(nonEmptyFiles.size());
            for (MultipartFile file : nonEmptyFiles) {
                uploads.add(new CommunicationService.AttachmentUpload(
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getInputStream()
                ));
            }
            if (form.getMode() == SelectionMode.SELECTED_USERS) {
                communicationService.sendToSelectedUsers(
                        form.getSubject(), form.getBody(), form.getRecipientIds(), uploads);
            } else if (uploads.isEmpty()) {
                communicationService.send(
                        form.getSubject(), form.getBody(), form.getMode(), form.targetId());
            } else {
                communicationService.sendWithAttachments(
                        form.getSubject(), form.getBody(), form.getMode(), form.targetId(), uploads);
            }
        } catch (InvalidRecipientSelectionException e) {
            errors.rejectValue("mode", "invalid", e.getMessage());
            return showForm(model);
        } catch (InvalidFileException e) {
            model.addAttribute("errorMessage", e.getMessage());
            return showForm(model);
        } catch (IOException e) {
            model.addAttribute("errorMessage", "Impossibile leggere uno dei file allegati.");
            return showForm(model);
        }

        redirect.addFlashAttribute("successMessage", SUCCESS_MESSAGE);
        return "redirect:/banco/comunicazioni/nuova";
    }

    private String showForm(Model model) {
        model.addAttribute("modes", SelectionMode.values());
        model.addAttribute("measures", communicationService.selectableMeasures());
        model.addAttribute("recipients", communicationService.selectableRecipients());
        return FORM_VIEW;
    }
}
