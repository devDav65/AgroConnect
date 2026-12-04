package tg.agriconnect.storage.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.storage.domain.PrivateDocument;

public interface PrivateDocumentRepository extends JpaRepository<PrivateDocument, UUID> {

    List<PrivateDocument> findTop200ByStatusAndCreatedAtBefore(PrivateDocument.Status status, Instant before);
}
