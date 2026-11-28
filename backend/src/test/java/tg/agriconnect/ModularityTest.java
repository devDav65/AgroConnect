package tg.agriconnect;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Vérifie les frontières entre modules (pas de cycle, pas d'accès aux types internes d'un autre module). */
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(AgriConnectApplication.class);

    @Test
    void verifiesModuleBoundaries() {
        modules.verify();
    }

    @Test
    void writesModuleDocumentation() {
        // Diagrammes PlantUML et canevas des modules dans target/spring-modulith-docs
        new Documenter(modules).writeDocumentation();
    }
}
