package com.javanix.blog;

import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;

import com.javanix.portal.testkit.PortalArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** The portal's shared machine-checkable review rules, applied to Blog's packages (see docs/REVIEW_LESSONS.md). */
class ArchitectureTests {

    private static final String BASE = "com.javanix.blog";
    private static final String[] MODULES = {BASE + ".identity", BASE + ".posts", BASE + ".media"};

    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE);

    @Test
    void noNativeQueriesAndNoHandWrittenJdbc() {
        PortalArchitectureRules.noNativeQueries().check(classes);
        PortalArchitectureRules.noHandWrittenJdbc().check(classes);
    }

    @Test
    void interfaceHasMoreThanOneImplementationOrIsFrameworkProvided() {
        freeze(PortalArchitectureRules.interfacesHaveMoreThanOneImplementation(BASE)).check(classes);
    }

    @Test
    void everyModuleRootClassIsUsedByAnotherModule() {
        freeze(PortalArchitectureRules.moduleRootClassesAreUsedByAnotherModule(MODULES)).check(classes);
    }

    @Test
    void timeComesFromAClock() {
        PortalArchitectureRules.timeComesFromAClock().check(classes);
    }

    @Test
    void constructorInjectionOnly() {
        PortalArchitectureRules.constructorInjectionOnly().check(classes);
    }

    @Test
    void noStandardStreams() {
        PortalArchitectureRules.noStandardStreams().check(classes);
    }
}
