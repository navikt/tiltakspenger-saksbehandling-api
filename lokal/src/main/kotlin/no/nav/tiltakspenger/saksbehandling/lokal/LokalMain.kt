package no.nav.tiltakspenger.saksbehandling.lokal

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.routing.Route
import no.nav.tiltakspenger.libs.tid.zoneIdOslo
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.lokal.infra.route.localDevRoutes
import no.nav.tiltakspenger.saksbehandling.start
import java.time.Clock

/**
 * Starter opp serveren lokalt med postgres og auth i docker og in-memory fakes.
 * Gjenbruker lokale innstillinger i [Configuration]
 * Gjenbruker fakes fra testene.
 * Dette er et alternativ til å starte opp serveren med docker-compose (som bruker wiremock for eksterne tjenester).
 */
fun main() {
    requireLocalCluster(System.getenv("NAIS_CLUSTER_NAME"))
    System.setProperty("logback.configurationFile", Configuration.logbackConfigurationFile)
    System.setProperty("org.apache.avro.SERIALIZABLE_PACKAGES", Configuration.avroSerializablePackages)

    val log = KotlinLogging.logger {}
    log.info { "Starter lokal server. Bruker default postgres i docker og in-memory fakes." }

    Thread.setDefaultUncaughtExceptionHandler { _, e ->
        log.error(e) { e.message }
    }

    val clock = Clock.system(zoneIdOslo)
    val localApplicationContext = LocalApplicationContext(usePdfgenrs = true, clock)
    start(
        log = log,
        host = "127.0.0.1",
        isNais = false,
        clock = clock,
        applicationContext = localApplicationContext,
        tilleggsruter = Route::localDevRoutes,
    )
}
