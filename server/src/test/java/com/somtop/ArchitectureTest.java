package com.somtop;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.somtop", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest {
    @ArchTest
    static final ArchRule common_should_not_depend_on_business_modules =
            noClasses().that().resideInAPackage("..common..")
                    .should().dependOnClassesThat().resideInAPackage("..modules..");

    @ArchTest
    static final ArchRule controllers_should_not_depend_on_mappers =
            noClasses().that().haveSimpleNameEndingWith("Controller")
                    .should().dependOnClassesThat().haveSimpleNameEndingWith("Mapper");
}
