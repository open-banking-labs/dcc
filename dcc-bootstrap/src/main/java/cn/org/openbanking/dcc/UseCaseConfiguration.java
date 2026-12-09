package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.app.GeneratorPort;
import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.SystemIdGenerator;
import cn.org.openbanking.dcc.app.artifact.ArtifactUseCase;
import cn.org.openbanking.dcc.app.export.ExportRenderer;
import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.domain.platform.EntityQuota;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.drift.DatabaseDriftUseCase;
import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import cn.org.openbanking.dcc.app.governance.ChangeRequestUseCase;
import cn.org.openbanking.dcc.app.governance.QualityRuleUseCase;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.app.list.ListUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.app.platform.PlatformUseCase;
import cn.org.openbanking.dcc.app.platform.FakePaymentGateway;
import cn.org.openbanking.dcc.app.platform.PaymentGateway;
import cn.org.openbanking.dcc.app.publish.PublishUseCase;
import cn.org.openbanking.dcc.app.search.SearchUseCase;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.artifact.TargetSchema;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFileStore;
import cn.org.openbanking.dcc.domain.export.ExportJobStore;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.governance.AuditLog;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestRepository;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

/** Assembles the use cases once; REST and MCP inject the very same bean instances. */
@Configuration(proxyBeanMethods = false)
public class UseCaseConfiguration {

    @Bean
    public SearchUseCase searchUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                       EntityRepository entities, ReferenceCounter references) {
        return new SearchUseCase(concepts, dictionaries, entities, references);
    }

    @Bean
    public DescribeUseCase describeUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                           EntityRepository entities) {
        return new DescribeUseCase(concepts, dictionaries, entities);
    }

    @Bean
    public ListUseCase listUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                   EntityRepository entities, MaterializationStore materializations,
                                   ReferenceCounter references) {
        return new ListUseCase(concepts, dictionaries, entities, materializations, references);
    }

    @Bean
    public ValidateUseCase validateUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                           EntityRepository entities, QualityRuleRepository rules) {
        return new ValidateUseCase(concepts, dictionaries, entities, rules);
    }

    @Bean
    public ApplyUseCase applyUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                     EntityRepository entities, ChangeRequestStore changeRequests,
                                     EntityQuota quota) {
        return new ApplyUseCase(concepts, dictionaries, entities, changeRequests, quota);
    }

    @Bean
    public MapUseCase mapUseCase(EntityRepository entities, DictionaryRepository dictionaries,
                                 MaterializationStore materializations, ArtifactStore artifacts,
                                 TenantProvider tenants) {
        return new MapUseCase(entities, dictionaries, materializations, artifacts, tenants);
    }

    @Bean
    public ArtifactUseCase artifactUseCase(ArtifactStore artifacts) {
        return new ArtifactUseCase(artifacts);
    }

    @Bean
    public DriftUseCase driftUseCase(EntityRepository entities, MaterializationStore materializations,
                                     ArtifactStore artifacts) {
        return new DriftUseCase(entities, materializations, artifacts);
    }

    @Bean
    public DatabaseDriftUseCase databaseDriftUseCase(ArtifactStore artifacts,
                                                     MaterializationStore materializations,
                                                     Optional<TargetSchema> target,
                                                     @Value("${dcc.drift.default-schema:public}") String defaultSchema) {
        return new DatabaseDriftUseCase(artifacts, materializations, target, defaultSchema);
    }

    @Bean
    public GenerateUseCase generateUseCase(EntityRepository entities, DictionaryRepository dictionaries,
                                           MaterializationStore materializations, GeneratorPort generator,
                                           QualityRuleRepository rules) {
        return new GenerateUseCase(entities, dictionaries, materializations, generator, rules);
    }

    @Bean
    public PaymentGateway paymentGateway() {
        return new FakePaymentGateway();
    }

    @Bean
    public PlatformUseCase platformUseCase(PlatformStore store, PaymentGateway paymentGateway) {
        return new PlatformUseCase(store, paymentGateway);
    }

    @Bean
    public PublishUseCase publishUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                         EntityRepository entities) {
        return new PublishUseCase(concepts, dictionaries, entities);
    }

    @Bean
    public QualityRuleUseCase qualityRuleUseCase(QualityRuleRepository rules) {
        return new QualityRuleUseCase(rules);
    }

    @Bean
    public ChangeRequestUseCase changeRequestUseCase(ChangeRequestRepository requests, EntityRepository entities,
                                                     AuditLog audit) {
        return new ChangeRequestUseCase(requests, entities, audit);
    }

    @Bean
    public ImpactUseCase impactUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                                       EntityRepository entities, ReferenceCounter references) {
        return new ImpactUseCase(concepts, dictionaries, entities, references);
    }

    /** Background exports must see the same tenant as the request that created them. */
    @Bean
    public TaskExecutor exportTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("dcc-export-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setTaskDecorator(task -> {
            SecurityContext context = SecurityContextHolder.getContext();
            return () -> {
                SecurityContextHolder.setContext(context);
                try {
                    task.run();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
        });
        executor.initialize();
        return executor;
    }

    /** ADR-0011: one registry built from every @Component SqlDialect on the classpath. */
    @Bean
    public DialectRegistry dialectRegistry(List<SqlDialect> dialects) {
        return new DialectRegistry(dialects);
    }

    @Bean
    public ExportUseCase exportUseCase(ExportJobStore jobs, ExportRenderer renderer, ExportFileStore files,
                                       MaterializationStore materializations, DictionaryRepository dictionaries,
                                       EntityRepository entities, TenantProvider tenants,
                                       TaskExecutor exportTaskExecutor, DialectRegistry dialects) {
        IdGenerator ids = new SystemIdGenerator();
        return new ExportUseCase(jobs, renderer, files, materializations, dictionaries, entities, ids, tenants,
                exportTaskExecutor, dialects);
    }
}
