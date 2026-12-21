package it.unina.picus.files;

import it.unina.picus.files.api.FilePolicy;
import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.files.api.InvalidFileException;
import it.unina.picus.files.api.StoredFileDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FileStorageServiceIntegrationTest {

    @Autowired
    private FileStorageService fileStorageService;

    @Test
    void storesReadsAndDeletesValidPng() throws Exception {
        byte[] pngBytes = createPngBytes(32, 32);

        StoredFileDto stored = fileStorageService.store(
                "avatar.png",
                "image/png",
                new ByteArrayInputStream(pngBytes),
                FilePolicy.PROFILE_PHOTO
        );

        assertThat(stored.id()).isNotNull();
        assertThat(stored.filename()).isEqualTo("avatar.png");
        assertThat(stored.contentType()).isEqualTo("image/png");
        assertThat(stored.sizeBytes()).isEqualTo(pngBytes.length);
        assertThat(stored.sha256()).hasSize(64);

        try (InputStream in = fileStorageService.open(stored.id())) {
            assertThat(in.readAllBytes()).isEqualTo(pngBytes);
        }

        fileStorageService.delete(stored.id());
        assertThatThrownBy(() -> fileStorageService.metadata(stored.id()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsExecutableDisguisedAsPdf() {
        byte[] fakeExe = "MZ\u0090\u0000fake-executable".getBytes(StandardCharsets.ISO_8859_1);

        assertThatThrownBy(() -> fileStorageService.store(
                "documento.pdf",
                "application/pdf",
                new ByteArrayInputStream(fakeExe),
                FilePolicy.ATTACHMENT
        ))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("documento.pdf")
                .hasMessageContaining("Tipo di file non ammesso");
    }

    @Test
    void rejectsProfilePhotoOverTwoMegabytes() {
        byte[] oversized = new byte[(int) FilePolicy.PROFILE_PHOTO.maxBytes() + 10];
        oversized[0] = (byte) 0x89;
        oversized[1] = 0x50;
        oversized[2] = 0x4E;
        oversized[3] = 0x47;
        oversized[4] = 0x0D;
        oversized[5] = 0x0A;
        oversized[6] = 0x1A;
        oversized[7] = 0x0A;

        assertThatThrownBy(() -> fileStorageService.store(
                "big.png",
                "image/png",
                new ByteArrayInputStream(oversized),
                FilePolicy.PROFILE_PHOTO
        ))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("Dimensione massima superata");
    }

    private static byte[] createPngBytes(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
