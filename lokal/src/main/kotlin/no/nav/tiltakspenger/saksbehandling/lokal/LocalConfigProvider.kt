package no.nav.tiltakspenger.saksbehandling.lokal

import no.nav.tiltakspenger.saksbehandling.infra.setup.EnvironmentConfig
import no.nav.tiltakspenger.saksbehandling.infra.setup.EnvironmentConfigProvider
import no.nav.tiltakspenger.saksbehandling.infra.setup.LOCAL_CLUSTER

/** Registrert i `META-INF/services`, og gir [LocalConfig] uten clusternavn eller med clusteret [LOCAL_CLUSTER]. */
class LocalConfigProvider : EnvironmentConfigProvider {
    override val cluster = LOCAL_CLUSTER

    override fun hentConfig(): EnvironmentConfig = LocalConfig
}

/**
 * Lokale inngangspunkt starter bare uten clusternavn eller med clusteret [LOCAL_CLUSTER].
 * Sperren kjøres før noe bruker `Configuration` eller kontakter andre tjenester.
 */
fun requireLocalCluster(cluster: String?) {
    check(cluster == null || cluster == LOCAL_CLUSTER) {
        "Lokal kjøring krever at NAIS_CLUSTER_NAME mangler eller er $LOCAL_CLUSTER, men den er $cluster."
    }
}
