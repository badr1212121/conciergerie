package ma.badr.conciergerie;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The module boundaries, enforced by the build.
 *
 * <p>At 11pm you will want to make one small exception. These rules exist so
 * that you cannot. Intention is not an architecture; a failing build is.
 */
@AnalyzeClasses(
        packages = "ma.badr.conciergerie",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /**
     * A module may use another module's {@code api} package, never its
     * {@code internal} one. Reaching into internals means a schema change in
     * one module silently breaks another.
     */
    @ArchTest
    static final ArchRule modules_do_not_reach_into_each_others_internals =
            noClasses()
                    .that().resideOutsideOfPackage("..booking..")
                    .should().accessClassesThat().resideInAPackage("..booking.internal..")
                    .because("modules talk through api packages, not internals")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule finance_internals_are_private =
            noClasses()
                    .that().resideOutsideOfPackage("..finance..")
                    .should().accessClassesThat().resideInAPackage("..finance.internal..")
                    .because("modules talk through api packages, not internals")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule operations_internals_are_private =
            noClasses()
                    .that().resideOutsideOfPackage("..operations..")
                    .should().accessClassesThat().resideInAPackage("..operations.internal..")
                    .because("modules talk through api packages, not internals")
                    .allowEmptyShould(true);

    /**
     * The domain has no dependencies. Commission calculation must not know that
     * a database or a web framework exists — that is what keeps it testable in
     * milliseconds.
     */
    @ArchTest
    static final ArchRule domain_does_not_depend_on_spring =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat().resideInAPackage("org.springframework..")
                    .because("the domain is plain Java")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domain_does_not_depend_on_jpa =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat().resideInAPackage("jakarta.persistence..")
                    .because("persistence is an infrastructure concern")
                    .allowEmptyShould(true);

    /**
     * Money is never a double. See {@link ma.badr.conciergerie.shared.Money}.
     */
    @ArchTest
    static final ArchRule no_floating_point_money =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat().haveFullyQualifiedName("java.lang.Double")
                    .because("money uses Money/BigDecimal, never floating point")
                    .allowEmptyShould(true);

    /**
     * Time is injected, never read statically — otherwise testing "what happens
     * on day 5 of the month" means waiting for day 5.
     */
    @ArchTest
    static final ArchRule no_static_time_access =
            noClasses()
                    .that().resideInAPackage("ma.badr.conciergerie..")
                    .and().resideOutsideOfPackage("..config..")
                    .should().callMethod(java.time.LocalDate.class, "now")
                    .orShould().callMethod(java.time.LocalDateTime.class, "now")
                    .orShould().callMethod(java.time.Instant.class, "now")
                    .because("inject Clock instead, so time is testable")
                    .allowEmptyShould(true);
}
