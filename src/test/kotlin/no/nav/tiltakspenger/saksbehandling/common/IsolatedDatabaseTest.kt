package no.nav.tiltakspenger.saksbehandling.common

import no.nav.tiltakspenger.saksbehandling.infra.repo.TestDatabaseManager.Companion.ANTALL_ISOLERTE_DATABASER
import org.junit.jupiter.api.parallel.ResourceAccessMode
import org.junit.jupiter.api.parallel.ResourceLock
import org.junit.jupiter.api.parallel.ResourceLocksProvider
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Markerer en test som kjører med `runIsolated = true`, dvs. med eksklusiv tilgang til en av de isolerte databasene (som tømmes før testen).
 *
 * Gir to garantier:
 * 1. Runneren (JUnit) kjører aldri flere slike tester samtidig enn det finnes isolerte databaser, via [IsolerteDatabaselåser].
 * 2. [no.nav.tiltakspenger.saksbehandling.infra.repo.TestDatabaseManager] håndhever det samme i koden med en kø av ledige databaser, uavhengig av runner-konfigurasjon.
 *
 * Konvensjonen (alle `runIsolated = true`-tester skal ha annotasjonen) håndheves av [IsolatedDatabaseTestKonvensjonTest].
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@ResourceLock(providers = [IsolerteDatabaselåser::class])
annotation class IsolatedDatabaseTest

/**
 * Fordeler isolerte tester på [ANTALL_ISOLERTE_DATABASER] låser, én per isolert database.
 *
 * Hver test får én av låsene med READ_WRITE, så JUnit kjører maks én test per lås om gangen.
 * Testene fordeles etter tur i rekkefølgen JUnit oppdager dem, slik at låsene får like mange tester hver.
 * Låsen bestemmer ikke hvilken database testen får, det gjør køen i [no.nav.tiltakspenger.saksbehandling.infra.repo.TestDatabaseManager].
 */
class IsolerteDatabaselåser : ResourceLocksProvider {
    override fun provideForMethod(
        enclosingInstanceTypes: List<Class<*>>,
        testClass: Class<*>,
        testMethod: Method,
    ): Set<ResourceLocksProvider.Lock> {
        val nummer = tildelteLåser.computeIfAbsent("${testClass.name}#${testMethod.name}") {
            nesteLås.getAndIncrement() % ANTALL_ISOLERTE_DATABASER
        }
        return setOf(ResourceLocksProvider.Lock("$ISOLATED_DATABASE_RESOURCE-$nummer", ResourceAccessMode.READ_WRITE))
    }

    private companion object {
        val tildelteLåser = ConcurrentHashMap<String, Int>()
        val nesteLås = AtomicInteger()
    }
}

const val ISOLATED_DATABASE_RESOURCE = "tiltakspenger.isolated-database"
