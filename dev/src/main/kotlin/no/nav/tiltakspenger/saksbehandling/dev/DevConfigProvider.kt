package no.nav.tiltakspenger.saksbehandling.dev

import no.nav.tiltakspenger.saksbehandling.infra.setup.EnvironmentConfig
import no.nav.tiltakspenger.saksbehandling.infra.setup.EnvironmentConfigProvider

/**
 * Registrert i `META-INF/services`.
 * [DevConfig] leser påkrevde miljøvariabler når den initialiseres, så den hentes først når clusteret er dev-gcp.
 */
class DevConfigProvider : EnvironmentConfigProvider {
    override val cluster = CLUSTER

    override fun hentConfig(): EnvironmentConfig = DevConfig

    companion object {
        const val CLUSTER = "dev-gcp"
    }
}
