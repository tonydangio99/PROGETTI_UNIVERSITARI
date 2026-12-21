package it.unina.picus.mail.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.containsString;

class HttpMailServiceTest {

    @Test
    void sendPostsJsonBodyToMailService() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8081");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HttpMailService service = new HttpMailService(builder.build(), "");

        server.expect(requestTo("http://localhost:8081/internal/mail/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"to\":\"casaluce@opt.it\"")))
                .andExpect(content().string(containsString("\"template\":\"welcome-account\"")))
                .andExpect(content().string(containsString("\"temporaryPassword\":\"Segreta1!\"")))
                .andRespond(withSuccess());

        service.send("casaluce@opt.it", "welcome-account", Map.of(
                "email", "casaluce@opt.it",
                "roleLabel", "Organizzazione Partner Territoriale (OPT)",
                "temporaryPassword", "Segreta1!",
                "loginUrl", "/login"));

        server.verify();
    }
}
