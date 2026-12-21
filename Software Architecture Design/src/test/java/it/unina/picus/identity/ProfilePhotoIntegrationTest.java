package it.unina.picus.identity;

import it.unina.picus.files.infrastructure.SpringDataStoredFileRepository;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.application.AccountAdministrationService;
import it.unina.picus.organizations.application.CreateAccountCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProfilePhotoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private AccountAdministrationService accountAdministrationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private SpringDataStoredFileRepository storedFileRepository;

    @Test
    void defaultAvatarIsServedWhenUserHasNoPhoto() throws Exception {
        String bancoEmail = "banco.default." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        mockMvc.perform(get("/profilo/foto").with(user(bancoEmail).roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType("image/svg+xml"));
    }

    @Test
    void allAccountRolesCanUploadReplaceAndRemoveProfilePhoto() throws Exception {
        String bancoEmail = "banco.photo." + UUID.randomUUID() + "@banco.it";
        UUID bancoId = identityService.registerUser(bancoEmail, "password", Role.BANCO);

        String optEmail = "opt.photo." + UUID.randomUUID() + "@opt.it";
        UUID optId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, optEmail, "063049", "Via Roma 1", "OPT Test", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        String opEmail = "op.photo." + UUID.randomUUID() + "@op.it";
        UUID opId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPERATORE, opEmail, "063049", "Via Roma 2", null, null,
                OperatorCategory.ESTERNO_OPT, "Mario", "Rossi", "M",
                LocalDate.of(1990, 5, 15), "Napoli", null, null
        ));

        verifyUploadAndResize(bancoEmail, "BANCO", bancoId);
        verifyUploadAndResize(optEmail, "OPT", optId);
        verifyUploadAndResize(opEmail, "OPERATORE", opId);
    }

    @Test
    void invalidOrCorruptedImageIsRejectedWithoutOverwritingPreviousPhoto() throws Exception {
        String email = "opt.corrupt." + UUID.randomUUID() + "@opt.it";
        UUID optId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, email, "063049", "Via Roma 1", "OPT Corrupt", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        MockMultipartFile validPng = new MockMultipartFile(
                "file", "ok.png", "image/png", createImageBytes("png", 120, 80)
        );
        mockMvc.perform(multipart("/profilo/foto")
                        .file(validPng)
                        .with(user(email).roles("OPT"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        UUID originalFileId = userAccountRepository.findById(optId).orElseThrow().getAvatarFileId();
        assertThat(originalFileId).isNotNull();

        byte[] corruptedPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01, 0x02
        };
        MockMultipartFile badFile = new MockMultipartFile(
                "file", "corrupted.png", "image/png", corruptedPng
        );
        mockMvc.perform(multipart("/profilo/foto")
                        .file(badFile)
                        .with(user(email).roles("OPT"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"))
                .andExpect(flash().attributeExists("errorMessage"));

        MockMultipartFile fakeExe = new MockMultipartFile(
                "file", "malware.png", "image/png",
                "MZ\u0090\u0000not-an-image".getBytes(StandardCharsets.ISO_8859_1)
        );
        mockMvc.perform(multipart("/profilo/foto")
                        .file(fakeExe)
                        .with(user(email).roles("OPT"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"))
                .andExpect(flash().attributeExists("errorMessage"));

        UserAccount stillIntact = userAccountRepository.findById(optId).orElseThrow();
        assertThat(stillIntact.getAvatarFileId()).isEqualTo(originalFileId);
    }

    @Test
    void enforcesVisibilityRulesOnUserPhotoEndpoint() throws Exception {
        String bancoEmail = "banco.vis." + UUID.randomUUID() + "@banco.it";
        UUID bancoId = identityService.registerUser(bancoEmail, "password", Role.BANCO);

        String opt1Email = "opt1.vis." + UUID.randomUUID() + "@opt.it";
        UUID opt1Id = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, opt1Email, "063049", "Via Roma 1", "OPT 1", "12345678903",
                null, null, null, null, null, null, null, null
        ));

        String opt2Email = "opt2.vis." + UUID.randomUUID() + "@opt.it";
        UUID opt2Id = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, opt2Email, "063049", "Via Roma 2", "OPT 2", "12345678911",
                null, null, null, null, null, null, null, null
        ));

        // Banco vede le foto di tutti
        mockMvc.perform(get("/utenti/{id}/foto", opt1Id).with(user(bancoEmail).roles("BANCO")))
                .andExpect(status().isOk());

        // OPT vede la propria e quella del Banco, ma non quella di un'altra OPT (QS#28)
        mockMvc.perform(get("/utenti/{id}/foto", opt1Id).with(user(opt1Email).roles("OPT")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/utenti/{id}/foto", bancoId).with(user(opt1Email).roles("OPT")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/utenti/{id}/foto", opt2Id).with(user(opt1Email).roles("OPT")))
                .andExpect(status().isNotFound());
    }

    @Test
    void areaPersonaleRendersProfilePictureSectionBetweenTitleAndEditableFields() throws Exception {
        String email = "banco.ui." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(email, "password", Role.BANCO);

        MvcResult result = mockMvc.perform(get("/area-personale").with(user(email).roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cambia la tua immagine di profilo")))
                .andReturn();

        String html = result.getResponse().getContentAsString();
        int titleIdx = html.indexOf("Area Personale</h1>");
        int avatarIdx = html.indexOf("Cambia la tua immagine di profilo");
        int editableIdx = html.indexOf("Dati Account Banco Alimentare");
        assertThat(titleIdx).isPositive();
        assertThat(avatarIdx).isGreaterThan(titleIdx);
        assertThat(editableIdx).isGreaterThan(avatarIdx);
    }

    private void verifyUploadAndResize(String email, String role, UUID userId) throws Exception {
        MockMultipartFile jpgFile = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", createImageBytes("jpg", 400, 300)
        );
        mockMvc.perform(multipart("/profilo/foto")
                        .file(jpgFile)
                        .with(user(email).roles(role))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"))
                .andExpect(flash().attributeExists("successMessage"));

        UUID firstFileId = userAccountRepository.findById(userId).orElseThrow().getAvatarFileId();
        assertThat(firstFileId).isNotNull();

        MvcResult photoResult = mockMvc.perform(get("/profilo/foto").with(user(email).roles(role)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType("image/jpeg"))
                .andReturn();

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(photoResult.getResponse().getContentAsByteArray()));
        assertThat(decoded.getWidth()).isEqualTo(256);
        assertThat(decoded.getHeight()).isEqualTo(256);

        // Sostituzione con PNG elimina il vecchio file
        MockMultipartFile pngFile = new MockMultipartFile(
                "file", "photo2.png", "image/png", createImageBytes("png", 100, 100)
        );
        mockMvc.perform(multipart("/profilo/foto")
                        .file(pngFile)
                        .with(user(email).roles(role))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        UUID secondFileId = userAccountRepository.findById(userId).orElseThrow().getAvatarFileId();
        assertThat(secondFileId).isNotNull().isNotEqualTo(firstFileId);
        assertThat(storedFileRepository.findById(firstFileId)).isEmpty();

        // Rimozione foto
        mockMvc.perform(post("/profilo/foto/rimuovi")
                        .with(user(email).roles(role))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        assertThat(userAccountRepository.findById(userId).orElseThrow().getAvatarFileId()).isNull();
        assertThat(storedFileRepository.findById(secondFileId)).isEmpty();
    }

    private static byte[] createImageBytes(String format, int width, int height) throws Exception {
        int type = "png".equals(format) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage img = new BufferedImage(width, height, type);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.DARK_GRAY);
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }
}
