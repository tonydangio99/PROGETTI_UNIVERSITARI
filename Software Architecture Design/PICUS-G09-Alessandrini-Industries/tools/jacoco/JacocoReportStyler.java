import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * Post-processes the generated JaCoCo HTML report so every page carries the
 * PICUS chrome: brand-only navbar (no links), the classic footer and a
 * "Ritorna al login" button below the coverage block.
 *
 * Run by the exec-maven-plugin right after jacoco:report (phase verify):
 *   java JacocoReportStyler.java <basedir> <reportDir>
 * Fragments and CSS live in src/main/resources/jacoco-report/, assets in
 * src/main/resources/static/images/. Idempotent: styled pages are skipped.
 */
public class JacocoReportStyler {

    private static final String LOGIN_URL = "http://localhost:8080/login";
    private static final String MARKER = "picus-jacoco-navbar";
    private static final List<String> IMAGES = List.of(
            "picus-logo.png",
            "picus-logo-dark.png",
            "image.png",
            "fondazione-cariplo.png",
            "cdo-opere-sociali.png",
            "alessandrini-emblem.png",
            "alessandrini-emblem-dark.png");

    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.err.println("Usage: JacocoReportStyler <basedir> <reportDir>");
            System.exit(2);
        }
        Path baseDir = Path.of(args[0]).toAbsolutePath().normalize();
        Path reportDir = Path.of(args[1]).toAbsolutePath().normalize();
        if (!Files.isDirectory(reportDir)) {
            System.out.println("[jacoco-styler] report dir not found, skipping: " + reportDir);
            return;
        }

        Path fragmentsDir = baseDir.resolve("src/main/resources/jacoco-report");
        Path assetsDir = reportDir.resolve("jacoco-resources/picus");
        Files.createDirectories(assetsDir);
        Files.copy(fragmentsDir.resolve("picus-jacoco.css"),
                assetsDir.resolve("picus-jacoco.css"), StandardCopyOption.REPLACE_EXISTING);
        Path imagesDir = baseDir.resolve("src/main/resources/static/images");
        for (String image : IMAGES) {
            Path source = imagesDir.resolve(image);
            if (Files.exists(source)) {
                Files.copy(source, assetsDir.resolve(image), StandardCopyOption.REPLACE_EXISTING);
            }
        }

        String navbar = Files.readString(fragmentsDir.resolve("navbar.html"), StandardCharsets.UTF_8);
        String footer = Files.readString(fragmentsDir.resolve("footer.html"), StandardCharsets.UTF_8);
        String backButton = "<div class=\"picus-jacoco-back\">"
                + "<a class=\"picus-jacoco-btn\" href=\"" + LOGIN_URL + "\">Ritorna al login</a></div>\n";

        int[] count = {0};
        try (Stream<Path> pages = Files.walk(reportDir)) {
            pages.filter(p -> p.getFileName().toString().endsWith(".html"))
                    .forEach(page -> {
                        try {
                            if (stylePage(page, reportDir, navbar, footer, backButton)) {
                                count[0]++;
                            }
                        } catch (IOException e) {
                            throw new IllegalStateException("Cannot style " + page, e);
                        }
                    });
        }
        System.out.println("[jacoco-styler] styled " + count[0] + " report page(s) in " + reportDir);
    }

    private static boolean stylePage(Path page, Path reportDir, String navbar, String footer,
                                     String backButton) throws IOException {
        String html = Files.readString(page, StandardCharsets.UTF_8);
        if (html.contains(MARKER)) {
            return false;
        }
        int depth = reportDir.relativize(page).getNameCount() - 1;
        String prefix = "../".repeat(depth);

        String cssLink = "<link rel=\"stylesheet\" href=\"" + prefix
                + "jacoco-resources/picus/picus-jacoco.css\" type=\"text/css\"/>";
        html = insertBefore(html, "</head>", cssLink);

        String navbarHtml = navbar.replace("__PREFIX__", prefix);
        int bodyTagEnd = html.indexOf('>', html.toLowerCase().indexOf("<body"));
        if (bodyTagEnd >= 0) {
            html = html.substring(0, bodyTagEnd + 1) + "\n" + navbarHtml + html.substring(bodyTagEnd + 1);
        }

        html = insertBefore(html, "<div class=\"footer\">", backButton);
        html = insertBefore(html, "</body>", footer.replace("__PREFIX__", prefix));
        Files.writeString(page, html, StandardCharsets.UTF_8);
        return true;
    }

    private static String insertBefore(String html, String anchor, String insertion) {
        int idx = html.toLowerCase().indexOf(anchor.toLowerCase());
        if (idx < 0) {
            return html;
        }
        return html.substring(0, idx) + insertion + "\n" + html.substring(idx);
    }
}
