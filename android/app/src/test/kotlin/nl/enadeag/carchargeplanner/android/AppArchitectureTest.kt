package nl.enadeag.carchargeplanner.android

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.AccessTarget
import com.tngtech.archunit.core.domain.JavaAccess
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import nl.enadeag.carchargeplanner.engine.forecast.HttpGet
import org.junit.jupiter.api.Test

/**
 * The few rules that keep the engine free of Android and the app's parts free of cycles, and the network, TLS and
 * logs safe for the API keys and the location (ADR 0001, ADR 0010).
 */
class AppArchitectureTest {

    private val classes = ClassFileImporter()
        .withImportOption(MAIN_CODE_ONLY)
        .importPackages("nl.enadeag.carchargeplanner")

    private val appClasses = ClassFileImporter().withImportOption(MAIN_CODE_ONLY).importPackages(APP)

    @Test
    fun `the engine has no Android and no desktop`() {
        noClasses().that().resideInAPackage("..engine..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "android..", "androidx..", "javafx..", "java.awt..", "javax.swing..", "org.freedesktop..",
            )
            .check(classes)
    }

    @Test
    fun `the engine does not know its clients`() {
        noClasses().that().resideInAPackage("..engine..")
            .should().dependOnClassesThat().resideInAnyPackage("..android..", "..desktop..", "..platform..")
            .check(classes)
    }

    @Test
    fun `the app's parts have no cycles`() {
        slices().matching("nl.enadeag.carchargeplanner.android.(*)..").should().beFreeOfCycles().check(classes)
    }

    @Test
    fun onlyTheHttpGetOpensNetworkConnections() {
        ONLY_THE_HTTP_GET_OPENS_CONNECTIONS.check(appClasses)
    }

    @Test
    fun noClassChangesHowTlsIsChecked() {
        NO_CLASS_CHANGES_HOW_TLS_IS_CHECKED.check(appClasses)
    }

    @Test
    fun noClassChangesTheNetworkOfTheWholeApp() {
        NO_CLASS_CHANGES_THE_NETWORK_OF_THE_APP.check(appClasses)
    }

    @Test
    fun requestAddressesNeverReachALog() {
        REQUEST_ADDRESSES_NEVER_REACH_A_LOG.check(appClasses)
    }

    private companion object {
        const val APP = "nl.enadeag.carchargeplanner.android"

        val HTTP_GET: String = AndroidHttpGet::class.java.name

        // AGP puts each variant's local tests in folders such as debugUnitTest, which DoNotIncludeTests does not know
        val MAIN_CODE_ONLY = ImportOption { location -> !location.contains("UnitTest/") }

        val NETWORK_TYPES = setOf(
            "java.net.URLConnection", "java.net.HttpURLConnection", "java.net.JarURLConnection",
            "javax.net.ssl.HttpsURLConnection",
            "java.net.Socket", "java.net.ServerSocket", "java.net.DatagramSocket", "java.net.MulticastSocket",
            "javax.net.SocketFactory", "javax.net.ssl.SSLSocketFactory", "javax.net.ssl.SSLSocket",
            "java.nio.channels.SocketChannel", "java.nio.channels.ServerSocketChannel",
            "java.nio.channels.DatagramChannel", "java.nio.channels.AsynchronousSocketChannel",
            "java.nio.channels.AsynchronousServerSocketChannel",
            "android.app.DownloadManager", "android.net.SSLCertificateSocketFactory",
        )

        val NETWORK_PACKAGES = arrayOf(
            "java.net.http..", "okhttp3..", "com.squareup.okhttp..", "android.webkit..", "android.net.http..",
            "org.apache.http..", "org.chromium.net..", "io.ktor.client..", "retrofit2..",
        )

        val OPENS_A_CONNECTION = DescribedPredicate.describe<JavaClass>(
            "open network connections (URLConnection, sockets, socket channels, DownloadManager)") { type ->
            type.name in NETWORK_TYPES
        }

        // an access, not only a call, so a method reference such as url::openStream is caught as well
        val CONNECT_THROUGH_A_URL_OR_NETWORK = DescribedPredicate.describe<JavaAccess<*>>(
            "connect through URL.openConnection/openStream/getContent, Kotlin's URL.readText/readBytes or "
                + "android.net.Network") { access ->
            val owner = access.targetOwner.name
            owner == "java.net.URL" && access.name in setOf("openConnection", "openStream", "getContent")
                || owner == "kotlin.io.TextStreamsKt" && access.name in setOf("readText", "readBytes")
                || owner == "android.net.Network"
                && access.name in setOf("openConnection", "getSocketFactory", "bindSocket")
        }

        val TLS_CHECKS = setOf(
            "javax.net.ssl.TrustManager", "javax.net.ssl.X509TrustManager", "javax.net.ssl.X509ExtendedTrustManager",
            "javax.net.ssl.TrustManagerFactory", "javax.net.ssl.HostnameVerifier",
            "android.net.SSLCertificateSocketFactory", "android.net.http.X509TrustManagerExtensions",
        )

        val CHECK_TLS = DescribedPredicate.describe<JavaClass>(
            "check certificates or host names (trust managers, host name verifiers)") { type ->
            type.name in TLS_CHECKS
        }

        val TAMPER_WITH_TLS = DescribedPredicate.describe<JavaAccess<*>>(
            "set up TLS of their own (SSLContext.init or setDefault, an HttpsURLConnection's socket factory or "
                + "host name verifier, the security providers or properties)") { access ->
            val owner = access.targetOwner.name
            owner == "javax.net.ssl.SSLContext" && access.name in setOf("init", "setDefault")
                || owner == "javax.net.ssl.HttpsURLConnection" && access.name in setOf("setSSLSocketFactory",
                "setDefaultSSLSocketFactory", "setHostnameVerifier", "setDefaultHostnameVerifier")
                || owner == "java.security.Security" && access.name in setOf("setProperty", "addProvider",
                "insertProviderAt", "removeProvider")
        }

        val CHANGE_THE_NETWORK_OF_THE_PROCESS = DescribedPredicate.describe<JavaAccess<*>>(
            "change how every connection of the process works (the default proxy selector, authenticator, cookie "
                + "handler or response cache, URL's stream handlers, URLConnection's content handlers, following "
                + "redirects for every HttpURLConnection, a system property or the live set System.getProperties hands "
                + "out, as ArchUnit cannot read which and the TLS and proxy ones reach every connection)") { access ->
            val owner = access.targetOwner.name
            owner in setOf("java.net.ProxySelector", "java.net.Authenticator", "java.net.CookieHandler",
                "java.net.ResponseCache") && access.name == "setDefault"
                || owner == "java.net.URL" && access.name == "setURLStreamHandlerFactory"
                || owner == "java.net.URLConnection" && access.name == "setContentHandlerFactory"
                || owner == "java.net.HttpURLConnection" && access.name == "setFollowRedirects"
                || owner == "java.lang.System"
                && access.name in setOf("setProperty", "setProperties", "clearProperty", "getProperties")
        }

        val WRITE_PAST_SLF4J = DescribedPredicate.describe<JavaAccess<*>>(
            "write to the console (System.out, System.err, Kotlin's print and println) or print a stack trace there "
                + "(printStackTrace())") { access ->
            val owner = access.targetOwner.name
            owner == "java.lang.System" && access.name in setOf("out", "err")
                || owner == "kotlin.io.ConsoleKt" && access.name in setOf("print", "println")
                || access.name == "printStackTrace"
                && (access.target as? AccessTarget.CodeUnitAccessTarget)?.rawParameterTypes?.isEmpty() == true
        }

        val THE_HTTP_GET = DescribedPredicate.describe<JavaClass>("are the app's HttpGet or nested in it") { type ->
            type.name == HTTP_GET || type.name.startsWith("$HTTP_GET$")
        }

        val ONLY_THE_HTTP_GET_OPENS_CONNECTIONS = noClasses().that(DescribedPredicate.not(THE_HTTP_GET))
            .should().dependOnClassesThat(OPENS_A_CONNECTION)
            .orShould().dependOnClassesThat().resideInAnyPackage(*NETWORK_PACKAGES)
            .orShould().accessTargetWhere(CONNECT_THROUGH_A_URL_OR_NETWORK)
            .because("every request goes through the HttpGet the app hands the engine, which keeps its contract on "
                + "redirects, timeouts and size (ADR 0010)")

        val NO_CLASS_CHANGES_HOW_TLS_IS_CHECKED = noClasses()
            .should().dependOnClassesThat(CHECK_TLS)
            .orShould().accessTargetWhere(TAMPER_WITH_TLS)
            .because("the app trusts the certificates and checks the host names as Android does; its own trust "
                + "manager or host name verifier is how an app lets a forged certificate through")

        val NO_CLASS_CHANGES_THE_NETWORK_OF_THE_APP = noClasses()
            .should().accessTargetWhere(CHANGE_THE_NETWORK_OF_THE_PROCESS)
            .because("such a setting reaches every connection, AndroidHttpGet's too, around the contract it keeps on "
                + "redirects and what it sends")

        val HANDLE_REQUEST_ADDRESSES = DescribedPredicate.describe<JavaClass>(
            "make or read the address of a request to a provider") { type ->
            type.accessesFromSelf.any { access -> access.targetOwner.name == HttpGet.Request::class.java.name }
        }

        val REQUEST_ADDRESSES_NEVER_REACH_A_LOG = noClasses().that(HANDLE_REQUEST_ADDRESSES)
            .should().dependOnClassesThat().resideInAPackage("org.slf4j..")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("android.util.Log")
            .orShould().accessTargetWhere(WRITE_PAST_SLF4J)
            .orShould().callMethodWhere(DescribedPredicate.describe("print a stack trace") { call ->
                call.name == "printStackTrace" && call.targetOwner.isAssignableTo(Throwable::class.java)
            })
            .because("an address can hold an API key and the home's coordinates, so what makes or sends one logs "
                + "nothing, as in the engine and the desktop (ADR 0001)")
    }
}
