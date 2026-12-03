package tg.agriconnect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Exporte le contrat OpenAPI dans {@code packages/api-client/openapi.json}, source de la
 * génération du client TypeScript ({@code make gen-api}). La CI vérifie que le fichier versionné
 * est à jour.
 */
@SpringBootTest(
        properties = {
            "springdoc.api-docs.enabled=true",
            "springdoc.writer-with-default-pretty-printer=true",
            "app.security.expose-api-docs=true"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestSmsConfiguration.class})
class OpenApiExportTest {

    static final Path OUTPUT = Path.of("..", "packages", "api-client", "openapi.json");

    @Autowired
    MockMvc mvc;

    @Test
    void exportsOpenApiContract() throws Exception {
        MvcResult result =
                mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        String json = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(json).contains("\"openapi\"");

        Files.createDirectories(OUTPUT.getParent());
        Files.writeString(OUTPUT, json.strip() + "\n", StandardCharsets.UTF_8);
    }
}
