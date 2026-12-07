package nl.enadeag.carchargeplanner;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethodCall;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Set;
import nl.enadeag.carchargeplanner.engine.forecast.HttpGet;
import nl.enadeag.carchargeplanner.start.JdkHttpGet;

/** The few rules that keep the engine, the desktop and the platforms apart, and the network and logs safe. */
@AnalyzeClasses(packages = "nl.enadeag.carchargeplanner", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule engineHasNoUserInterfaceOrDesktopBus = noClasses()
            .that().resideInAPackage("..engine..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "javafx..", "java.awt..", "javax.swing..", "org.freedesktop..", "atlantafx..")
            .because("the engine also has to run on a machine without a desktop");

    @ArchTest
    static final ArchRule engineDoesNotKnowItsClients = noClasses()
            .that().resideInAPackage("..engine..")
            .should().dependOnClassesThat().resideInAnyPackage("..desktop..", "..platform..");

    @ArchTest
    static final ArchRule desktopDoesNotKnowThePlatforms = noClasses()
            .that().resideInAPackage("..desktop..")
            .should().dependOnClassesThat().resideInAPackage("..platform..")
            .because("the composition root picks the platform's parts");

    @ArchTest
    static final ArchRule noCyclesBetweenTheTopLevelPackages = slices()
            .matching("nl.enadeag.carchargeplanner.(*)..")
            .should().beFreeOfCycles();

    /** The call names the exception's own class, a subclass of Throwable, whichever overload is called. */
    private static final DescribedPredicate<JavaMethodCall> PRINT_A_STACK_TRACE = DescribedPredicate.describe(
            "print a stack trace",
            call -> call.getName().equals("printStackTrace") && call.getTargetOwner().isAssignableTo(Throwable.class));

    private static final DescribedPredicate<JavaClass> HANDLE_REQUEST_ADDRESSES = DescribedPredicate.describe(
            "make or read the address of a request to a provider",
            type -> type.getAccessesFromSelf().stream()
                    .anyMatch(access -> access.getTargetOwner().isEquivalentTo(HttpGet.Request.class)));

    @ArchTest
    static final ArchRule requestAddressesNeverReachALog = noClasses()
            .that(HANDLE_REQUEST_ADDRESSES).and().resideOutsideOfPackage("..engine..")
            .should().dependOnClassesThat().haveFullyQualifiedName(System.Logger.class.getName())
            .orShould().dependOnClassesThat().resideInAnyPackage("java.util.logging..", "org.slf4j..")
            .orShould().accessField(System.class, "out")
            .orShould().accessField(System.class, "err")
            .orShould().callMethodWhere(PRINT_A_STACK_TRACE)
            .because("an address can hold an API key and the home's coordinates, so what makes or sends one logs "
                    + "nothing; ProviderConformance checks what the providers' errors say");

    private static DescribedPredicate<JavaClass> notPartOf(String topLevelClassName) {
        return DescribedPredicate.describe("are not part of " + topLevelClassName,
                type -> !type.getName().equals(topLevelClassName) && !type.getName().startsWith(topLevelClassName + "$"));
    }

    @ArchTest
    static final ArchRule onlyOneClassMakesHttpCalls = noClasses()
            .that(notPartOf(JdkHttpGet.class.getName()))
            .should().dependOnClassesThat().resideInAPackage("java.net.http..")
            .because("every provider asks through the HttpGet port, so a test can answer instead (ADR 0001)");

    /** The types that check certificates and host names, as in the engine's and the Android app's rules. */
    private static final Set<String> TLS_CHECKS = Set.of(
            "javax.net.ssl.TrustManager", "javax.net.ssl.X509TrustManager", "javax.net.ssl.X509ExtendedTrustManager",
            "javax.net.ssl.TrustManagerFactory", "javax.net.ssl.HostnameVerifier");

    private static final DescribedPredicate<JavaClass> CHECK_TLS = DescribedPredicate.describe(
            "check certificates or host names (trust managers, host name verifiers)",
            type -> TLS_CHECKS.contains(type.getName()));

    private static final DescribedPredicate<JavaAccess<?>> TAMPER_WITH_TLS = DescribedPredicate.describe(
            "set up TLS of their own (SSLContext.init or setDefault, an HttpsURLConnection's socket factory or host "
                    + "name verifier, the security providers or properties)",
            access -> {
                var owner = access.getTargetOwner().getName();
                var name = access.getName();
                return owner.equals("javax.net.ssl.SSLContext") && Set.of("init", "setDefault").contains(name)
                        || owner.equals("javax.net.ssl.HttpsURLConnection") && Set.of("setSSLSocketFactory",
                                "setDefaultSSLSocketFactory", "setHostnameVerifier", "setDefaultHostnameVerifier")
                                .contains(name)
                        || owner.equals("java.security.Security") && Set.of("setProperty", "addProvider",
                                "insertProviderAt", "removeProvider").contains(name);
            });

    @ArchTest
    static final ArchRule onlyTheHttpGetMayTouchTheChecksOfTls = noClasses()
            .that(notPartOf(JdkHttpGet.class.getName()))
            .should().dependOnClassesThat(CHECK_TLS)
            .orShould().accessTargetWhere(TAMPER_WITH_TLS)
            .because("the app trusts the certificates and checks the host names as the JDK does; an own trust manager "
                    + "or host name verifier lets a forged certificate through, so only the one HttpGet, which owns "
                    + "the connections, may ever set TLS up (ADR 0001, ADR 0010)");

    private static final DescribedPredicate<JavaAccess<?>> CHANGE_THE_NETWORK_OF_THE_PROCESS =
            DescribedPredicate.describe("change how every connection of the process works (the default proxy "
                    + "selector, authenticator, cookie handler or response cache, URL's stream handlers, "
                    + "URLConnection's content handlers, following redirects for every HttpURLConnection, a system "
                    + "property or the live set System.getProperties hands out, as ArchUnit cannot read which and the "
                    + "TLS and proxy ones reach every connection)",
                    access -> {
                        var owner = access.getTargetOwner().getName();
                        var name = access.getName();
                        return Set.of("java.net.ProxySelector", "java.net.Authenticator", "java.net.CookieHandler",
                                "java.net.ResponseCache").contains(owner) && name.equals("setDefault")
                                || owner.equals("java.net.URL") && name.equals("setURLStreamHandlerFactory")
                                || owner.equals("java.net.URLConnection") && name.equals("setContentHandlerFactory")
                                || owner.equals("java.net.HttpURLConnection") && name.equals("setFollowRedirects")
                                || owner.equals("java.lang.System")
                                && Set.of("setProperty", "setProperties", "clearProperty", "getProperties")
                                        .contains(name);
                    });

    @ArchTest
    static final ArchRule onlyTheHttpGetMayChangeTheNetworkOfTheProcess = noClasses()
            .that(notPartOf(JdkHttpGet.class.getName()))
            .should().accessTargetWhere(CHANGE_THE_NETWORK_OF_THE_PROCESS)
            .because("such a setting reaches every connection of the process, around the contract the HttpGet keeps "
                    + "on redirects and what it sends (ADR 0001, ADR 0010)");
}
