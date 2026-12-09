package no.nav.tiltakspenger.saksbehandling.lokal

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.tid.zoneIdOslo
import no.nav.tiltakspenger.saksbehandling.SaksbehandlingApp
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.lokal.infra.route.LokaleRuter
import java.time.Clock

/**
 * Starter opp serveren lokalt med postgres i docker og in-memory fakes.
 * Gjenbruker lokale innstillinger i [Configuration]
 * Gjenbruker fakes fra testene.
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
    SaksbehandlingApp(
        applicationContext = localApplicationContext,
        tilleggsruter = LokaleRuter(localApplicationContext),
    ).start(
        log = log,
        host = "127.0.0.1",
        isNais = false,
    )
}
