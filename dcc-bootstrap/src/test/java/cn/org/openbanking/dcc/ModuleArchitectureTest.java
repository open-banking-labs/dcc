package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.mcp.McpProtocolMapper;
import cn.org.openbanking.dcc.adapter.web.ProtocolMapper;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.client.MapResponse;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.generator.ArtifactGenerator;
import cn.org.openbanking.dcc.infra.persistence.JpaEntityRepository;
import cn.org.openbanking.dcc.security.SecurityProperties;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Layering gate for the whole Maven reactor. This test lives in {@code dcc-bootstrap} on purpose:
 * bootstrap depends on every production module, so a single classpath scan sees all of them.
 * Package constants are the exact module roots (never a catch-all {@code ..} pattern).
 */
class ModuleArchitectureTest {

    private static final String ROOT = "cn.org.openbanking.dcc";
    private static final String DOMAIN = ROOT + ".domain";
    private static final String APP = ROOT + ".app";
    private static final String CLIENT = ROOT + ".client";
    private static final String INFRA = ROOT + ".infra";
    private static final String GENERATOR = ROOT + ".generator";
    private static final String SECURITY = ROOT + ".security";
    private static final String WEB = ROOT + ".adapter.web";
    private static final String MCP = ROOT + ".adapter.mcp";
    /** Bootstrap classes (DccApplication, ...) sit directly in the root package. */
    private static final String BOOTSTRAP = ROOT;

    /** Complete production-module classpath: dcc-bootstrap pulls in every module. */
    private static final JavaClasses CLASSES = new ClassFileImporter().importPackages(
            DOMAIN, APP, CLIENT, INFRA, GENERATOR, SECURITY, WEB, MCP, BOOTSTRAP);

    @Test
    void importsClassesFromEveryProductionModule() {
        assertThat(CLASSES.contain(Code.class)).as("dcc-domain").isTrue();
        assertThat(CLASSES.contain(MetadataKind.class)).as("dcc-app").isTrue();
        assertThat(CLASSES.contain(MapResponse.class)).as("dcc-client").isTrue();
        assertThat(CLASSES.contain(JpaEntityRepository.class)).as("dcc-infra").isTrue();
        assertThat(CLASSES.contain(ArtifactGenerator.class)).as("dcc-generator").isTrue();
        assertThat(CLASSES.contain(SecurityProperties.class)).as("dcc-security").isTrue();
        assertThat(CLASSES.contain(ProtocolMapper.class)).as("dcc-adapter-web").isTrue();
        assertThat(CLASSES.contain(McpProtocolMapper.class)).as("dcc-adapter-mcp").isTrue();
        assertThat(CLASSES.contain(DccApplication.class)).as("dcc-bootstrap").isTrue();
    }

    @Test
    void domainDoesNotDependOnFrameworksOrIo() {
        ArchRule rule = noClasses()
                .that().resideInAPackage(DOMAIN + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.persistence..",
                        "javax.persistence..",
                        "java.io..",
                        "java.nio.file..",
                        "java.net..");
        rule.check(CLASSES);
    }

    @Test
    void appDoesNotDependOnOuterLayers() {
        ArchRule rule = noClasses()
                .that().resideInAPackage(APP + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        GENERATOR + "..",
                        INFRA + "..",
                        WEB + "..",
                        MCP + "..",
                        SECURITY + "..",
                        BOOTSTRAP);
        rule.check(CLASSES);
    }

    @Test
    void adaptersDoNotDependOnInfrastructureOrGenerator() {
        ArchRule rule = noClasses()
                .that().resideInAnyPackage(WEB + "..", MCP + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        INFRA + "..",
                        GENERATOR + "..",
                        BOOTSTRAP);
        rule.check(CLASSES);
    }

    @Test
    void adaptersOnlyUseAppClientSecurityAndDomain() {
        ArchRule web = noClasses()
                .that().resideInAPackage(WEB + "..")
                .should(onlyDependOnDccModules(WEB, APP, CLIENT, SECURITY, DOMAIN));
        ArchRule mcp = noClasses()
                .that().resideInAPackage(MCP + "..")
                .should(onlyDependOnDccModules(MCP, APP, CLIENT, SECURITY, DOMAIN));
        web.check(CLASSES);
        mcp.check(CLASSES);
    }

    @Test
    void infrastructureDoesNotDependOnAppOrAdapters() {
        ArchRule rule = noClasses()
                .that().resideInAPackage(INFRA + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        APP + "..",
                        WEB + "..",
                        MCP + "..",
                        GENERATOR + "..",
                        SECURITY + "..",
                        BOOTSTRAP);
        rule.check(CLASSES);
    }

    @Test
    void securityDoesNotDependOnApp() {
        ArchRule rule = noClasses()
                .that().resideInAPackage(SECURITY + "..")
                .should().dependOnClassesThat().resideInAPackage(APP + "..");
        rule.check(CLASSES);
    }

    /**
     * Adapter classes may only reference their own module plus the shared kernel and the use-case
     * facade. {@code dcc-domain} stays allowed because adapters map domain enums/exceptions in their
     * method signatures; the forbidden targets (infra, generator, bootstrap, the other adapter) are
     * rejected here precisely rather than through a vague {@code ..adapter..} rule.
     */
    private static ArchCondition<JavaClass> onlyDependOnDccModules(String owner, String... allowed) {
        List<String> permitted = new ArrayList<>();
        permitted.add(owner);
        permitted.addAll(List.of(allowed));
        return new ArchCondition<>("only depend on " + String.join(", ", permitted)) {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                for (Dependency dependency : item.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass();
                    String targetPackage = target.getPackageName();
                    if (!isDccPackage(targetPackage)) {
                        continue;
                    }
                    boolean ok = permitted.stream().anyMatch(module -> within(targetPackage, module));
                    if (!ok) {
                        events.add(SimpleConditionEvent.violated(dependency,
                                item.getName() + " -> " + target.getName()));
                    }
                }
            }
        };
    }

    private static boolean isDccPackage(String packageName) {
        return packageName.equals(ROOT) || packageName.startsWith(ROOT + ".");
    }

    private static boolean within(String packageName, String module) {
        return packageName.equals(module) || packageName.startsWith(module + ".");
    }
}
