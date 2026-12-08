package cn.org.openbanking.dcc.domain;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class DomainArchitectureTest {

    private final JavaClasses classes = new ClassFileImporter().importPackages("cn.org.openbanking.dcc.domain");

    @Test
    void domainDoesNotDependOnFrameworksOrIo() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("cn.org.openbanking.dcc.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.persistence..",
                        "javax.persistence..",
                        "java.io..",
                        "java.nio.file..",
                        "java.net..");
        rule.check(classes);
    }

    @Test
    void l1DoesNotDependOnL2() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..domain.catalog..")
                .should().dependOnClassesThat().resideInAPackage("..domain.model..");
        rule.check(classes);
    }
}
