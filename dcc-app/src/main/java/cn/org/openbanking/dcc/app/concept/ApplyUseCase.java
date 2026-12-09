package cn.org.openbanking.dcc.app.concept;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.kind.ApplyKindHandler;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.app.platform.UsageRecorder;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.platform.EntityQuota;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

/** Single write entry point; kind-specific logic lives in {@link ApplyKindHandler}s. */
public class ApplyUseCase {

    public record Command(MetadataKind kind, Map<String, Object> payload, ApplyMode mode, String message) {
    }

    public record Result(String code, String version, String status, ChangeKind changeKind,
                         String changeRequestId) {
    }

    private final HandlerRegistry<ApplyKindHandler> handlers;
    private final UsageRecorder usage;

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests) {
        this(concepts, dictionaries, entities, changeRequests, () -> { });
    }

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests, EntityQuota quota) {
        this(concepts, dictionaries, entities, changeRequests, quota, () -> UUID.randomUUID(), Clock.systemUTC());
    }

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests, IdGenerator ids, Clock clock) {
        this(concepts, dictionaries, entities, changeRequests, () -> { }, ids, clock);
    }

    public ApplyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                        ChangeRequestStore changeRequests, EntityQuota quota, IdGenerator ids, Clock clock) {
        this(KindRegistries.of(concepts, dictionaries, entities, null, changeRequests, quota, null, null,
                ids, clock).apply());
    }

    public ApplyUseCase(HandlerRegistry<ApplyKindHandler> handlers) {
        this(handlers, UsageRecorder.none());
    }

    public ApplyUseCase(HandlerRegistry<ApplyKindHandler> handlers, UsageRecorder usage) {
        this.handlers = handlers;
        this.usage = usage;
    }

    @Transactional
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.mode() == null) {
            throw new ValidationFailedException("mode is required", "mode");
        }
        if (command.payload() == null) {
            throw new ValidationFailedException("payload is required", "payload");
        }
        if (command.message() == null || command.message().isBlank()) {
            throw new ValidationFailedException("message is required", "message");
        }
        Result result = handlers.require(command.kind()).apply(command);
        // A breaking change only creates a change request; nothing was written, so nothing is metered.
        if (result != null && result.changeRequestId() == null) {
            usage.record(UsageRecorder.APPLY);
        }
        return result;
    }
}
