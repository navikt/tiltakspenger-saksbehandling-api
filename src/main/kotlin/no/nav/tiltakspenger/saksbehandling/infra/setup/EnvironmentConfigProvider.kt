package no.nav.tiltakspenger.saksbehandling.infra.setup

/**
 * Leverer konfigurasjonen for et navngitt Nais-cluster som appen ikke selv har konfigurasjon for.
 * Implementasjonen lastes med [java.util.ServiceLoader] og må ligge i en egen modul som bare er med i imaget for det clusteret.
 */
interface EnvironmentConfigProvider {
    /** Verdien av `NAIS_CLUSTER_NAME` provideren gjelder for. */
    val cluster: String

    fun hentConfig(): EnvironmentConfig
}
