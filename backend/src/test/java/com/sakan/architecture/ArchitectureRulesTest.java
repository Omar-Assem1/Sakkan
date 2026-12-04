package com.sakan.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import jakarta.persistence.Entity;

/**
 * SCRUM-162 (layer rules: controller -> service -> repository) and
 * SCRUM-163 (modular monolith boundaries, NFR-10).
 *
 * <p>Pre-existing cross-module violations owned by other team members are frozen via
 * ArchUnit's {@code FreezingArchRule} (see {@code src/test/resources/archunit_store})
 * so no new violations can be introduced while existing debt is resolved incrementally.
 * The {@code contract} and {@code payment} modules are additionally checked with strict,
 * unfrozen rules.
 */
@RegressionTest
@UnitTest
class ArchitectureRulesTest {

    private static final Pattern MODULE_PATTERN = Pattern.compile("^com\\.sakan\\.([^.]+)\\..*");
    private static final Pattern MODULE_REPO_PATTERN = Pattern.compile("^com\\.sakan\\.([^.]+)\\.repository\\..*");

    private static final List<String> FEATURE_MODULES = List.of(
            "admin",
            "auth",
            "contract",
            "demo",
            "lead",
            "location",
            "maintenance",
            "offer",
            "payment",
            "property",
            "review",
            "roommate",
            "user",
            "useradmin",
            "viewing");

    private static JavaClasses productionClasses;

    @BeforeAll
    static void importProductionClasses() {
        productionClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.sakan");
    }

    // --- SCRUM-162: Layer Rules (controller -> service -> repository) ---

    @Test
    @DisplayName("SCRUM-162: Controllers must not access repositories directly")
    void controllersMustNotAccessRepositories() {
        ArchRule rule = noClasses()
                .that().resideInAnyPackage("com.sakan..web..", "com.sakan..controller..")
                .or().areAnnotatedWith(RestController.class)
                .or().areAnnotatedWith(Controller.class)
                .should().dependOnClassesThat().resideInAPackage("com.sakan..repository..")
                .because("Controllers must delegate through services and never access repositories directly");

        rule.check(productionClasses);
    }

    @Test
    @DisplayName("SCRUM-162: Controllers must not return JPA @Entity types")
    void controllersMustNotReturnJpaEntities() {
        ArchRule rule = methods()
                .that().arePublic()
                .and().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                .or().areDeclaredInClassesThat().areAnnotatedWith(Controller.class)
                .should(notReturnJpaEntity())
                .because("Controllers must return DTOs only, never JPA @Entity classes");

        rule.check(productionClasses);
    }

    @Test
    @DisplayName("SCRUM-162: Repositories must not depend on services or controllers")
    void repositoriesMustNotDependOnServicesOrControllers() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.sakan..repository..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.sakan..service..", "com.sakan..web..", "com.sakan..controller..")
                .because("Layering flows one way: controller -> service -> repository");

        rule.check(productionClasses);
    }

    @Test
    @DisplayName("SCRUM-162: Services must not depend on controllers")
    void servicesMustNotDependOnControllers() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.sakan..service..")
                .should().dependOnClassesThat().resideInAnyPackage("com.sakan..web..", "com.sakan..controller..")
                .because("Services must not depend upward on web/controller classes");

        rule.check(productionClasses);
    }

    // --- SCRUM-163: Modular Monolith Dependency Rules (NFR-10) ---

    @Test
    @DisplayName("SCRUM-163: common module must not depend on feature modules (pre-existing violations frozen)")
    void commonMustNotDependOnFeatureModules() {
        String[] featurePackages = FEATURE_MODULES.stream()
                .map(m -> "com.sakan." + m + "..")
                .toArray(String[]::new);

        ArchRule rule = freeze(noClasses()
                .that().resideInAPackage("com.sakan.common..")
                .should().dependOnClassesThat().resideInAnyPackage(featurePackages)
                .because("Shared common infrastructure must not depend on feature modules (NFR-10)"));

        rule.check(productionClasses);
    }

    @Test
    @DisplayName("SCRUM-163: Feature modules must not access another module's repository package (pre-existing violations frozen)")
    void modulesMustNotAccessOtherModulesRepositories() {
        ArchRule rule = freeze(classes()
                .that().resideInAPackage("com.sakan..")
                .should(notDependOnAnotherModulesRepository())
                .because("Modules must communicate through services, never another module's repository (NFR-10)"));

        rule.check(productionClasses);
    }

    @Test
    @DisplayName("SCRUM-163 (strict M5): contract and payment modules have zero boundary violations")
    void contractAndPaymentModulesHaveZeroBoundaryViolations() {
        String[] otherReposForContract = FEATURE_MODULES.stream()
                .filter(m -> !m.equals("contract"))
                .map(m -> "com.sakan." + m + ".repository..")
                .toArray(String[]::new);

        noClasses()
                .that().resideInAPackage("com.sakan.contract..")
                .should().dependOnClassesThat().resideInAnyPackage(otherReposForContract)
                .because("contract module must never import another module's repository")
                .check(productionClasses);

        String[] otherReposForPayment = FEATURE_MODULES.stream()
                .filter(m -> !m.equals("payment"))
                .map(m -> "com.sakan." + m + ".repository..")
                .toArray(String[]::new);

        noClasses()
                .that().resideInAPackage("com.sakan.payment..")
                .should().dependOnClassesThat().resideInAnyPackage(otherReposForPayment)
                .because("payment module must never import another module's repository")
                .check(productionClasses);

        noClasses()
                .that().resideInAPackage("com.sakan.payment..")
                .should().dependOnClassesThat().resideInAPackage("com.sakan.contract..")
                .because("payment module must not depend on contract module (only contract -> payment)")
                .check(productionClasses);
    }

    private static ArchCondition<JavaClass> notDependOnAnotherModulesRepository() {
        return new ArchCondition<>("not depend on another module's repository package") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                Matcher originMatcher = MODULE_PATTERN.matcher(item.getName());
                if (!originMatcher.matches()) {
                    return;
                }
                String originModule = originMatcher.group(1);
                if (!FEATURE_MODULES.contains(originModule)) {
                    return;
                }
                for (Dependency dep : item.getDirectDependenciesFromSelf()) {
                    Matcher targetMatcher = MODULE_REPO_PATTERN.matcher(dep.getTargetClass().getName());
                    if (targetMatcher.matches()) {
                        String targetModule = targetMatcher.group(1);
                        if (!targetModule.equals(originModule)) {
                            events.add(SimpleConditionEvent.violated(dep, dep.getDescription()));
                        }
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> notReturnJpaEntity() {
        return new ArchCondition<>("not return a JPA @Entity type") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                checkType(method, method.getReturnType(), events);
            }

            private void checkType(JavaMethod method, JavaType type, ConditionEvents events) {
                if (type instanceof JavaClass javaClass) {
                    if (javaClass.isAnnotatedWith(Entity.class)) {
                        events.add(SimpleConditionEvent.violated(
                                method,
                                method.getFullName() + " returns JPA @Entity " + javaClass.getName()));
                    }
                } else if (type instanceof JavaParameterizedType parameterized) {
                    checkType(method, parameterized.toErasure(), events);
                    for (JavaType arg : parameterized.getActualTypeArguments()) {
                        checkType(method, arg, events);
                    }
                }
            }
        };
    }
}
