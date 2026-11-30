package de.householdmanager.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

/**
 * Die Architekturregeln des Backends als ausführbare Tests.
 *
 * <p>Quelle der Wahrheit ist {@code AGENTS.md §Backend} (und die Skills
 * {@code backend-ports-adapters} sowie {@code code-review-gate/references/pruefgrundlage.md}).
 * Diese Klasse ist die <em>ausführbare</em> Fassung — wenn eine Regel hier
 * geändert wird, muss die zugehörige Prosa-Regel mitgezogen werden (der
 * Architektur-Reviewer prüft das).
 *
 * <p>Ändert sich eine Regel, ändert sich diese Datei mit. Deshalb sind die
 * {@code because}-Texte Teil der Regeln.
 *
 * <p>Die Regeln gelten für den **Produktionscode** ({@code DoNotIncludeTests}):
 * Testklassen im Fachkern (z. B. {@code WasteCalendarStaleTest} im Paket
 * {@code domain.model}) benutzen AssertJ und JUnit — das ist kein Verstoß gegen
 * die Schichtregel, sondern normale Testinfrastruktur.
 */
@AnalyzeClasses(packages = "de.householdmanager", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureRulesTest {

    @ArchTest
    static final ArchRule fachkern_kennt_nur_java_und_lombok =
            noClasses()
                    .that()
                    .resideInAPackage("..domain..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages("java..", "javax..", "lombok..", "..domain..")
                    .because("der Fachkern kennt keine Frameworks (AGENTS.md §Backend)");

    @ArchTest
    static final ArchRule fachkern_kennt_die_anwendung_nicht =
            noClasses()
                    .that()
                    .resideInAPackage("..domain..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("..application..")
                    .because("die Abhängigkeitsrichtung zeigt nach innen: domain kennt niemanden");

    @ArchTest
    static final ArchRule anwendung_kennt_keine_adapter_und_keine_technik =
            noClasses()
                    .that()
                    .resideInAPackage("..application..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..adapters..",
                            "jakarta.persistence..",
                            "jakarta.validation..",
                            "org.springframework.web..",
                            "org.springframework.data..",
                            "com.fasterxml..",
                            "tools.jackson..")
                    .because("die Anwendung kennt nur domain und ihre eigenen Ports");

    /**
     * Die Transaktionsgrenze liegt an der Use Case — nicht im Adapter.
     *
     * <p>Die Regel prüft <strong>Methoden</strong>: im Projekt trägt keine
     * Klasse {@code @Transactional} auf Klassenebene, sondern jede
     * transaktionale Methode einzeln. Eine Prüfung auf Klassenebene hätte
     * deshalb kein einziges Subjekt gehabt und keinen Verstoß gefunden.
     */
    @ArchTest
    static final ArchRule transaktionen_liegen_an_der_use_case =
            classes()
                    .that(new DescribedPredicate<JavaClass>("mit einer transaktionalen Methode") {
                        @Override
                        public boolean test(JavaClass candidate) {
                            return candidate.getMethods().stream()
                                    .anyMatch(method -> method.tryGetAnnotationOfType(Transactional.class)
                                            .isPresent());
                        }
                    })
                    .should()
                    .resideInAPackage("..application.usecase..")
                    .because("Transaktionen gehören an der Use-Case-Grenze, nicht in den Adapter")
                    // Ohne Produktionscode (z. B. im Architektur-Test selbst)
                    // hat die Regel nichts zu prüfen — das ist kein Verstoß.
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule persistenz_entities_liegen_im_persistence_adapter =
            classes()
                    .that()
                    .areAnnotatedWith(Entity.class)
                    .should()
                    .resideInAPackage("..adapters.outbound.persistence..")
                    .because("JPA-Entities sind Technik des ausgehenden Adapters");

    @ArchTest
    static final ArchRule controller_liegen_im_rest_adapter =
            classes()
                    .that()
                    .areAnnotatedWith(RestController.class)
                    .should()
                    .resideInAPackage("..adapters.inbound.rest..")
                    .because("HTTP ist ein eingehender Adapter");

    @ArchTest
    static final ArchRule dtos_sind_records =
            classes()
                    .that()
                    .resideInAPackage("..adapters.inbound.rest.dto..")
                    .should()
                    .beRecords()
                    .because("DTOs sind Records in adapters/inbound/rest/dto/");

    @ArchTest
    static final ArchRule ports_sind_interfaces =
            classes()
                    .that()
                    .resideInAPackage("..application.port..")
                    .and()
                    .areTopLevelClasses()
                    .should()
                    .beInterfaces()
                    .because("ein Port ist ein Interface, das der Kern definiert und der Adapter erfüllt");

    @ArchTest
    static final ArchRule keine_feldinjektion =
            noFields()
                    .should()
                    .beAnnotatedWith(Autowired.class)
                    .because("Verdrahtung läuft über Konstruktor-Injektion und den Composition Root");

    /**
     * Ein ausgehender Port wird im ausgehenden Adapter erfüllt — nicht in der
     * Anwendung und nicht im eingehenden Adapter.
     *
     * <p>Die Regel greift für jeden Adapter, der einen Port aus
     * {@code application.port.out} erfüllt: die Persistenz-Adapter, die
     * HTTP-Quellen (ICS, Rezeptquelle) und das Planungsmodell (Issue #38).
     * Sie hält die Richtung der Abhängigkeiten auch dann, wenn ein neuer
     * ausgehender Adapter dazukommt.
     */
    @ArchTest
    static final ArchRule ausgehende_adapter_liegen_im_ausgehenden_adapter =
            classes()
                    .that(new DescribedPredicate<JavaClass>("erfüllt einen ausgehenden Port") {
                        @Override
                        public boolean test(JavaClass candidate) {
                            return candidate.getAllRawInterfaces().stream()
                                    .anyMatch(port -> port.getPackageName()
                                            .equals("de.householdmanager.application.port.out"));
                        }
                    })
                    .should()
                    .resideInAPackage("..adapters.outbound..")
                    .because("ein ausgehender Port wird im ausgehenden Adapter erfüllt")
                    .allowEmptyShould(true);
}
