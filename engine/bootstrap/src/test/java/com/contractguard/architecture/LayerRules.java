package com.contractguard.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.lang.ArchRule;

/** Dependencias permitidas entre capas, expresadas a partir de un paquete raíz. */
record LayerRules(String root) {

    /** Lista cerrada: el dominio no usa ni siquiera JDBC o red del JDK. */
    ArchRule domainIsPure() {
        return classes().that().resideInAPackage(root + ".domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        root + ".domain..", "java.lang..", "java.util..", "java.math..", "java.time..")
                .allowEmptyShould(true);
    }

    ArchRule applicationOnlyUsesDomain() {
        return classes().that().resideInAPackage(root + ".application..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        root + ".application..", root + ".domain..", "java..")
                .allowEmptyShould(true);
    }

    ArchRule infrastructureDoesNotUseBootstrap() {
        return noClasses().that().resideInAPackage(root + ".infrastructure..")
                .should().dependOnClassesThat().resideInAPackage(root + ".bootstrap..")
                .allowEmptyShould(true);
    }
}
