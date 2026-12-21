package it.unina.picus.communications;

import it.unina.picus.communications.domain.CommunicationRepository;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.application.AccountAdministrationService;
import it.unina.picus.organizations.application.CreateAccountCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CommunicationAttachmentsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private AccountAdministrationService accountAdministrationService;

    @Autowired
    private CommunicationRepository communicationRepository;

    @Test
    void bancoCanSendWithAttachmentsAndAuthorizedRecipientCanDownloadWhileOthersGet404() throws Exception {
        String bancoEmail = "banco.att." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        String targetOptEmail = "opt.target." + UUID.randomUUID() + "@opt.it";
        UUID targetOptId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, targetOptEmail, "063049", "Via Roma 1", "OPT Target", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        String otherOptEmail = "opt.other." + UUID.randomUUID() + "@opt.it";
        accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, otherOptEmail, "063049", "Via Roma 2", "OPT Other", "12345678911",
                null, null, null, null, null, null, null, null
        ));

        byte[] pdfBytes = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        byte[] pngBytes = createPngBytes();

        MockMultipartFile pdf = new MockMultipartFile("attachments", "circolare.pdf", "application/pdf", pdfBytes);
        MockMultipartFile png = new MockMultipartFile("attachments", "locandina.png", "image/png", pngBytes);

        mockMvc.perform(multipart("/banco/comunicazioni")
                        .file(pdf)
                        .file(png)
                        .param("subject", "Circolare con allegati")
                        .param("body", "In allegato i documenti.")
                        .param("mode", SelectionMode.SINGLE_USER.name())
                        .param("recipientId", targetOptId.toString())
                        .with(user(bancoEmail).roles("BANCO"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/comunicazioni/nuova"));

        var sent = communicationRepository.findAllOrderBySentAtDesc().stream()
                .filter(c -> "Circolare con allegati".equals(c.getSubject()))
                .findFirst()
                .orElseThrow();
        assertThat(sent.getAttachmentFileIds()).hasSize(2);
        UUID pdfId = sent.getAttachmentFileIds().get(0);

        // Il destinatario vede nome e dimensione e scarica con header sicuri
        mockMvc.perform(get("/comunicazioni/{id}", sent.getId())
                        .with(user(targetOptEmail).roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("circolare.pdf")))
                .andExpect(content().string(containsString("locandina.png")));

        mockMvc.perform(get("/comunicazioni/{id}/allegati/{fileId}", sent.getId(), pdfId)
                        .with(user(targetOptEmail).roles("OPT")))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(content().bytes(pdfBytes));

        // Il Banco può scaricare e vedere gli allegati: dal dettaglio della singola
        // comunicazione inviata ogni allegato ha il suo link di download.
        mockMvc.perform(get("/banco/comunicazioni/{id}", sent.getId())
                        .with(user(bancoEmail).roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("circolare.pdf")))
                .andExpect(content().string(containsString(
                        "/banco/comunicazioni/" + sent.getId() + "/allegati/" + pdfId)))
                .andExpect(content().string(containsString("Scarica allegato")));

        mockMvc.perform(get("/banco/comunicazioni/{id}/allegati/{fileId}", sent.getId(), pdfId)
                        .with(user(bancoEmail).roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(pdfBytes));

        // Un'altra OPT che non ha ricevuto la comunicazione riceve 404 (ADR-012 / ADR-031)
        mockMvc.perform(get("/comunicazioni/{id}/allegati/{fileId}", sent.getId(), pdfId)
                        .with(user(otherOptEmail).roles("OPT")))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsDisguisedExecutableWithoutSendingCommunication() throws Exception {
        String bancoEmail = "banco.badatt." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        String optEmail = "opt.badatt." + UUID.randomUUID() + "@opt.it";
        UUID optId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, optEmail, "063049", "Via Roma 1", "OPT BadAtt", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        int beforeCount = communicationRepository.findAllOrderBySentAtDesc().size();

        MockMultipartFile fakePdf = new MockMultipartFile(
                "attachments",
                "falso.pdf",
                "application/pdf",
                "MZ\u0090\u0000not-a-pdf".getBytes(StandardCharsets.ISO_8859_1)
        );

        mockMvc.perform(multipart("/banco/comunicazioni")
                        .file(fakePdf)
                        .param("subject", "Comunicazione bloccata")
                        .param("body", "Non deve essere inviata.")
                        .param("mode", SelectionMode.SINGLE_USER.name())
                        .param("recipientId", optId.toString())
                        .with(user(bancoEmail).roles("BANCO"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tipo di file non ammesso")));

        assertThat(communicationRepository.findAllOrderBySentAtDesc()).hasSize(beforeCount);
    }

    @Test
    void rejectsAttachmentOver10MbNamingTheFileWithoutSending() throws Exception {
        String bancoEmail = "banco.bigatt." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        String optEmail = "opt.bigatt." + UUID.randomUUID() + "@opt.it";
        UUID optId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, optEmail, "063049", "Via Roma 1", "OPT BigAtt", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        int beforeCount = communicationRepository.findAllOrderBySentAtDesc().size();

        // 10_000_001 bytes: just over the 10 MB per-file limit of the acceptance criteria.
        MockMultipartFile oversized = new MockMultipartFile(
                "attachments", "troppo-grande.pdf", "application/pdf", pdfBytesOfSize(10_000_001));

        mockMvc.perform(multipart("/banco/comunicazioni")
                        .file(oversized)
                        .param("subject", "Comunicazione bloccata per dimensione")
                        .param("body", "Non deve essere inviata.")
                        .param("mode", SelectionMode.SINGLE_USER.name())
                        .param("recipientId", optId.toString())
                        .with(user(bancoEmail).roles("BANCO"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("troppo-grande.pdf: Dimensione massima superata")));

        assertThat(communicationRepository.findAllOrderBySentAtDesc()).hasSize(beforeCount);
    }

    @Test
    void acceptsAttachmentOfExactly10Mb() throws Exception {
        String bancoEmail = "banco.exactatt." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        String optEmail = "opt.exactatt." + UUID.randomUUID() + "@opt.it";
        UUID optId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, optEmail, "063049", "Via Roma 1", "OPT ExactAtt", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        MockMultipartFile exactly10Mb = new MockMultipartFile(
                "attachments", "esattamente-10mb.pdf", "application/pdf", pdfBytesOfSize(10_000_000));

        mockMvc.perform(multipart("/banco/comunicazioni")
                        .file(exactly10Mb)
                        .param("subject", "Comunicazione al limite")
                        .param("body", "Allegato da esattamente 10 MB.")
                        .param("mode", SelectionMode.SINGLE_USER.name())
                        .param("recipientId", optId.toString())
                        .with(user(bancoEmail).roles("BANCO"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/comunicazioni/nuova"));

        var sent = communicationRepository.findAllOrderBySentAtDesc().stream()
                .filter(c -> "Comunicazione al limite".equals(c.getSubject()))
                .findFirst()
                .orElseThrow();
        assertThat(sent.getAttachmentFileIds()).hasSize(1);
    }

    private static byte[] pdfBytesOfSize(int size) {
        byte[] header = "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII);
        byte[] data = new byte[size];
        java.util.Arrays.fill(data, (byte) '0');
        System.arraycopy(header, 0, data, 0, header.length);
        return data;
    }

    @Test
    void newCommunicationPageShowsPaperclipButtonAboveBodyTextarea() throws Exception {
        String bancoEmail = "banco.uiatt." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        mockMvc.perform(get("/banco/comunicazioni/nuova").with(user(bancoEmail).roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")))
                .andExpect(content().string(containsString("id=\"attachmentsInput\"")))
                .andExpect(content().string(containsString("comm-attach-btn")));
    }

    private static byte[] createPngBytes() throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 16, 16);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
