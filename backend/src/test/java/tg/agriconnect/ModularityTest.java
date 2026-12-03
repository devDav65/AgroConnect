package tg.agriconnect;

import java.net.URISyntaxException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;
import org.springframework.modulith.docs.Documenter.Options;

/** Vérifie les frontières entre modules (pas de cycle, pas d'accès aux types internes d'un autre module). */
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(AgriConnectApplication.class);

    @Test
    void verifiesModuleBoundaries() {
        modules.verify();
    }

    @Test
    void writesModuleDocumentation() throws URISyntaxException {
        // Diagrammes PlantUML et canevas des modules dans backend/target/spring-modulith-docs,
        // quel que soit le répertoire courant (sinon Modulith peut écrire dans ./build).
        Path testClasses = Path.of(ModularityTest.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        String outputFolder =
                testClasses.getParent().resolve("spring-modulith-docs").toString();
        new Documenter(modules, Options.defaults().withOutputFolder(outputFolder)).writeDocumentation();
    }
}
