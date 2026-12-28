package com.contractguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.contractguard.archfixture.application.ApplicationUsingSpring;
import com.contractguard.archfixture.domain.DomainUsingJdbc;
import com.contractguard.archfixture.infrastructure.InfrastructureUsingBootstrap;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

class ArchitectureTest {

    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.contractguard");

    private final LayerRules rules = new LayerRules("com.contractguard");
    private final LayerRules fixtureRules = new LayerRules("com.contractguard.archfixture");

    @Test
    void productionCodeRespectsLayers() {
        assertThat(PRODUCTION).isNotEmpty();
        rules.domainIsPure().check(PRODUCTION);
        rules.applicationOnlyUsesDomain().check(PRODUCTION);
        rules.infrastructureDoesNotUseBootstrap().check(PRODUCTION);
    }

    @Test
    void rulesDetectForbiddenDependencies() {
        assertViolated(fixtureRules.domainIsPure(), DomainUsingJdbc.class);
        assertViolated(fixtureRules.applicationOnlyUsesDomain(), ApplicationUsingSpring.class);
        assertViolated(fixtureRules.infrastructureDoesNotUseBootstrap(), InfrastructureUsingBootstrap.class);
    }

    private static void assertViolated(ArchRule rule, Class<?> offender) {
        var result = rule.evaluate(new ClassFileImporter().importClasses(offender));
        assertThat(result.hasViolation()).as("%s debe incumplir la regla", offender.getSimpleName()).isTrue();
    }
}
