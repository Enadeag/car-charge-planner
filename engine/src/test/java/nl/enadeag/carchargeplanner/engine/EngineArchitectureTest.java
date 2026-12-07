package nl.enadeag.carchargeplanner.engine;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Set;
import nl.enadeag.carchargeplanner.engine.forecast.HttpGet;

/** The few rules that keep the engine free of its clients and of any user interface, and its network and logs safe. */
@AnalyzeClasses(packages = "nl.enadeag.carchargeplanner.engine", importOptions = ImportOption.DoNotIncludeTests.class)
class EngineArchitectureTest {

    private static final String ENGINE = EngineArchitectureTest.class.getPackageName();

    @ArchTest
    static final ArchRule engineHasNoUserInterfaceOrDesktopBus = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    "javafx..", "java.awt..", "javax.swing..", "org.freedesktop..", "atlantafx..", "android..")
            .because("the engine also has to run on a machine without a desktop");

    @ArchTest
    static final ArchRule engineDoesNotKnowItsClients = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    "nl.enadeag.carchargeplanner.desktop..", "nl.enadeag.carchargeplanner.platform..",
                    "nl.enadeag.carchargeplanner.android..");

    @ArchTest
    static final ArchRule noCyclesBetweenTheEnginesParts = slices()
            .matching("nl.enadeag.carchargeplanner.engine.(*)..")
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule theEngineDoesNotUseJavasHttpClient = noClasses()
            .that().resideInAPackage(ENGINE + "..")
            .should().dependOnClassesThat().resideInAPackage("java.net.http..")
            .because("Android has no java.net.http; each platform hands the engine an HttpGet of its own (ADR 0010)");

    /** The same list as the Android app's {@code AppArchitectureTest}, without Android's own classes. */
    private static final Set<String> NETWORK_TYPES = Set.of(
            "java.net.URLConnection", "java.net.HttpURLConnection", "java.net.JarURLConnection",
            "javax.net.ssl.HttpsURLConnection",
            "java.net.Socket", "java.net.ServerSocket", "java.net.DatagramSocket", "java.net.MulticastSocket",
            "javax.net.SocketFactory", "javax.net.ssl.SSLSocketFactory", "javax.net.ssl.SSLSocket",
            "java.nio.channels.SocketChannel", "java.nio.channels.ServerSocketChannel",
            "java.nio.channels.DatagramChannel", "java.nio.channels.AsynchronousSocketChannel",
            "java.nio.channels.AsynchronousServerSocketChannel");

    private static final DescribedPredicate<JavaClass> OPEN_A_CONNECTION = DescribedPredicate.describe(
            "open network connections (URLConnection, sockets, socket channels)",
            type -> NETWORK_TYPES.contains(type.getName()));

    // an access, not only a call, so a method reference such as url::openStream is caught as well
    private static final DescribedPredicate<JavaAccess<?>> CONNECT_THROUGH_A_URL = DescribedPredicate.describe(
            "connect through URL.openConnection, openStream or getContent",
            access -> access.getTargetOwner().getName().equals("java.net.URL")
                    && Set.of("openConnection", "openStream", "getContent").contains(access.getName()));

    @ArchTest
    static final ArchRule theEngineOpensNoConnectionOfItsOwn = noClasses()
            .that().resideInAPackage(ENGINE + "..")
            .should().dependOnClassesThat(OPEN_A_CONNECTION)
            .orShould().accessTargetWhere(CONNECT_THROUGH_A_URL)
            .because("every request goes through the HttpGet the platform hands in, which keeps its contract on "
                    + "redirects, timeouts and size (ADR 0010)");

    /** The types that check certificates and host names, as in the Android app's {@code AppArchitectureTest}. */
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
    static final ArchRule theEngineLeavesTheChecksOfTlsAlone = noClasses()
            .that().resideInAPackage(ENGINE + "..")
            .should().dependOnClassesThat(CHECK_TLS)
            .orShould().accessTargetWhere(TAMPER_WITH_TLS)
            .because("the engine runs inside both apps, which trust the certificates and check the host names as "
                    + "their platform does; an own trust manager or host name verifier lets a forged certificate "
                    + "through (ADR 0010)");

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
    static final ArchRule theEngineLeavesTheNetworkOfTheProcessAlone = noClasses()
            .that().resideInAPackage(ENGINE + "..")
            .should().accessTargetWhere(CHANGE_THE_NETWORK_OF_THE_PROCESS)
            .because("such a setting reaches every connection of the app the engine runs in, its HttpGet's too, "
                    + "around the contract that keeps on redirects and what it sends (ADR 0010)");

    /**
     * The access names the exception's own class, a subclass of Throwable, whichever overload is called; an access,
     * not only a call, so a method reference such as {@code Throwable::printStackTrace} is caught as well.
     */
    private static final DescribedPredicate<JavaAccess<?>> PRINT_A_STACK_TRACE = DescribedPredicate.describe(
            "print a stack trace",
            access -> access.getName().equals("printStackTrace")
                    && access.getTargetOwner().isAssignableTo(Throwable.class));

    private static final DescribedPredicate<JavaClass> HANDLE_REQUEST_ADDRESSES = DescribedPredicate.describe(
            "make or read the address of a request to a provider",
            type -> type.getAccessesFromSelf().stream()
                    .anyMatch(access -> access.getTargetOwner().isEquivalentTo(HttpGet.Request.class)));

    @ArchTest
    static final ArchRule requestAddressesNeverReachALog = noClasses()
            .that().resideInAPackage(ENGINE + "..").and(HANDLE_REQUEST_ADDRESSES)
            .should().dependOnClassesThat().haveFullyQualifiedName(System.Logger.class.getName())
            .orShould().dependOnClassesThat().resideInAnyPackage("java.util.logging..", "org.slf4j..")
            .orShould().accessField(System.class, "out")
            .orShould().accessField(System.class, "err")
            .orShould().accessTargetWhere(PRINT_A_STACK_TRACE)
            .because("an address can hold an API key and the home's coordinates, so what makes or sends one logs "
                    + "nothing; ProviderConformance checks what the providers' errors say");
}
