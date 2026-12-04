package no.nav.tiltakspenger.saksbehandling.infra.setup

import no.nav.tiltakspenger.libs.common.Saksbehandlerrolle
import no.nav.tiltakspenger.libs.texas.AdRolle
import java.util.ServiceLoader

const val KAFKA_CONSUMER_GROUP_ID = "tiltakspenger-saksbehandling-api-consumer"

const val AUTOMATISK_SAKSBEHANDLER_ID = "tp-sak"

/** Navnet som vises for [AUTOMATISK_SAKSBEHANDLER_ID], blant annet i signaturen i vedtaksbrevene. */
const val AUTOMATISK_SAKSBEHANDLER_NAVN = "Automatisk saksbehandlet"

/**
 * Velger konfigurasjon ut fra Nais-clusteret.
 * `prod-gcp` bruker [ProdConfig] uten å lete etter providere.
 * Uten cluster brukes provideren for clusteret [LOCAL_CLUSTER], som bare finnes i lokalmodulen.
 * Produksjons- og utviklingsimaget har den ikke, så de feiler ved oppstart uten `NAIS_CLUSTER_NAME`.
 * Alle andre clustere, også [LOCAL_CLUSTER], krever nøyaktig én [EnvironmentConfigProvider] på classpath for det aktuelle clusteret.
 *
 * [providers] kalles ikke for prod.
 */
fun environmentConfigFor(
    cluster: String?,
    providers: () -> Iterable<EnvironmentConfigProvider> = { ServiceLoader.load(EnvironmentConfigProvider::class.java) },
): EnvironmentConfig {
    if (cluster == "prod-gcp") return ProdConfig
    val ønsketCluster = cluster ?: LOCAL_CLUSTER
    val treff = providers().filter { it.cluster == ønsketCluster }
    val provider = checkNotNull(treff.singleOrNull()) {
        if (cluster == null) {
            "NAIS_CLUSTER_NAME mangler, og lokal kjøring krever nøyaktig én EnvironmentConfigProvider for $LOCAL_CLUSTER fra lokalmodulen, men fant ${treff.size}."
        } else {
            "NAIS_CLUSTER_NAME er $cluster, og det krever nøyaktig én EnvironmentConfigProvider for clusteret, men fant ${treff.size}."
        }
    }
    val forventetProfil = if (ønsketCluster == LOCAL_CLUSTER) EnvironmentProfile.LOCAL else EnvironmentProfile.OTHER_NAIS_CLUSTER
    return provider.hentConfig().also {
        check(it.environmentProfile == forventetProfil) {
            "Konfigurasjonen for clusteret $ønsketCluster må ha profilen $forventetProfil, men har ${it.environmentProfile}."
        }
    }
}

/** Clusternavnet lokal kjøring bruker, og som provideren i lokalmodulen registrerer seg for. */
const val LOCAL_CLUSTER = "lokal"

object Configuration : EnvironmentConfig by environmentConfigFor(System.getenv("NAIS_CLUSTER_NAME")) {
    val alleAdRoller: List<AdRolle> by lazy {
        listOf(
            AdRolle(Saksbehandlerrolle.SAKSBEHANDLER, roleSaksbehandler),
            AdRolle(Saksbehandlerrolle.BESLUTTER, roleBeslutter),
            AdRolle(Saksbehandlerrolle.VEILEDER, roleVeileder),
            AdRolle(Saksbehandlerrolle.UTVIKLER, roleUtvikler),
            AdRolle(Saksbehandlerrolle.TILBAKEKREVING, roleTilbakekreving),
        )
    }

    fun isNais(): Boolean = environmentProfile != EnvironmentProfile.LOCAL

    fun isProd(): Boolean = environmentProfile == EnvironmentProfile.PROD

    fun gitHash(): String = appImage.substringAfterLast(":")

    data class DataBaseConf(val url: String)

    fun database(): DataBaseConf = DataBaseConf(url = dbJdbcUrl)

    val avroSerializablePackages: String = listOf(
        leesahAvroSerializablePackage,
        aktorV2AvroSerializablePackage,
    ).joinToString(",")
}
