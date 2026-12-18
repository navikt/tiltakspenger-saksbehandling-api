package no.nav.tiltakspenger.saksbehandling.infra.setup

import no.nav.tiltakspenger.libs.common.SaksnummerGenerator
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.TilbakekrevingshendelsePolicy
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import java.time.LocalDateTime

enum class EnvironmentProfile {
    LOCAL,

    /** Et Nais-cluster ut over prod, med konfigurasjon fra en [EnvironmentConfigProvider]. */
    OTHER_NAIS_CLUSTER,
    PROD,
}

data class HelvedSimuleringKonfigurasjon(
    val url: String,
    val scope: String,
) {
    companion object {
        val Prod = HelvedSimuleringKonfigurasjon("http://simulering.helved", "prod-gcp:helved:simulering")
    }
}

interface EnvironmentConfig {
    val environmentProfile: EnvironmentProfile
    val httpPort: Int
    val logbackConfigurationFile: String

    val roleSaksbehandler: String
    val roleBeslutter: String
    val roleVeileder: String
    val roleUtvikler: String
    val roleTilbakekreving: String
    val roleStrengtFortroligAdresse: String

    val electorPath: String
    val appImage: String
    val dbJdbcUrl: String

    val tokenEndpoint: String
    val tokenIntrospectionEndpoint: String
    val tokenExchangeEndpoint: String

    val pdlScope: String
    val pdlUrl: String

    val skjermingScope: String
    val skjermingUrl: String

    val tiltakshistorikkScope: String
    val tiltakshistorikkUrl: String

    val utbetalingScope: String
    val utbetalingUrl: String

    val helvedSimuleringScope: String
    val helvedSimuleringUrl: String

    val dokarkivScope: String
    val dokarkivUrl: String

    val dokdistScope: String
    val dokdistUrl: String

    val pdfgenrsUrl: String

    val microsoftScope: String
    val microsoftUrl: String

    val datadelingScope: String
    val datadelingUrl: String

    val meldekortApiScope: String
    val meldekortApiUrl: String

    val soknadApiScope: String
    val soknadApiUrl: String

    val aoKontorScope: String
    val aoKontorUrl: String

    val oppgaveScope: String
    val oppgaveUrl: String

    val sokosUtbetaldataScope: String
    val sokosUtbetaldataUrl: String

    val ungSakScope: String
    val ungSakUrl: String

    val tilgangsmaskinenScope: String
    val tilgangsmaskinenUrl: String

    val entraProxyScope: String
    val entraProxyUrl: String

    val tiltakspengerArenaScope: String
    val tiltakspengerArenaUrl: String

    val dpDatadelingScope: String
    val dpDatadelingUrl: String

    val safScope: String
    val safUrl: String

    val kabalScope: String
    val kabalUrl: String

    val arenaTiltaksdeltakerTopic: String
    val kometTiltaksdeltakerTopic: String
    val teamTiltakTiltaksdeltakerTopic: String
    val leesahTopic: String
    val aktorV2Topic: String
    val identhendelseTopic: String
    val tilbakekrevingTopic: String
    val utbetalingTopic: String
    val helvedStatusTopic: String

    /** Hvilken versjon av Hel Veds API nye saker sender utbetalinger med. */
    val oppdragsversjonForNyeSaker: Oppdragsversjon

    val saksnummerGenerator: SaksnummerGenerator

    /** Utbetalingsoversikten følger bare opp saker opprettet fra og med dette tidspunktet, og null betyr alle saker. */
    val utbetalingerFølgesOppFra: LocalDateTime?

    val tilbakekrevingshendelsePolicy: TilbakekrevingshendelsePolicy

    val leesahAvroSerializablePackage: String
    val aktorV2AvroSerializablePackage: String

    val saksbehandlingFrontendUrl: String

    /** Google Cloud-prosjektet appens logger ligger i, og null når appen ikke logger til Google Cloud. */
    val gcpProsjektId: String?

    /** Avgjør om en personident som er ny for systemet, kan lagres i miljøet. */
    fun tillaterIdent(fnr: Fnr): Boolean = true
}

class AvvistPersonident : RuntimeException("Personidenten er ikke tillatt i dette miljøet.")

private fun erAvvistPersonident(verdi: String?, tillaterIdent: (Fnr) -> Boolean): Boolean =
    verdi?.let { Fnr.tryFromString(it.trim()) }?.let(tillaterIdent) == false

fun krevTillatteBarn(
    identer: List<String?>,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    if (identer.any { erAvvistPersonident(it, tillaterIdent) }) throw AvvistPersonident()
}

fun krevTillattIdent(
    fnr: Fnr,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    if (!tillaterIdent(fnr)) throw AvvistPersonident()
}

data object ProdConfig : EnvironmentConfig {
    override val environmentProfile = EnvironmentProfile.PROD
    override val httpPort = 8080
    override val logbackConfigurationFile = "logback.xml"

    override val roleSaksbehandler: String = System.getenv("ROLE_SAKSBEHANDLER")
    override val roleBeslutter: String = System.getenv("ROLE_BESLUTTER")
    override val roleVeileder: String = System.getenv("ROLE_VEILEDER")
    override val roleUtvikler: String = System.getenv("ROLE_UTVIKLER")
    override val roleTilbakekreving: String = System.getenv("ROLE_TILBAKEKREVING")
    override val roleStrengtFortroligAdresse: String = System.getenv("ROLE_STRENGT_FORTROLIG_ADRESSE")

    override val electorPath: String = System.getenv("ELECTOR_PATH")
    override val appImage: String = System.getenv("NAIS_APP_IMAGE")
    override val dbJdbcUrl: String = System.getenv("DB_JDBC_URL")

    override val tokenEndpoint: String = System.getenv("NAIS_TOKEN_ENDPOINT")
    override val tokenIntrospectionEndpoint: String = System.getenv("NAIS_TOKEN_INTROSPECTION_ENDPOINT")
    override val tokenExchangeEndpoint: String = System.getenv("NAIS_TOKEN_EXCHANGE_ENDPOINT")

    override val microsoftScope = "https://graph.microsoft.com/.default"
    override val microsoftUrl = "graph.microsoft.com/v1.0"

    override val pdlScope = "prod-fss:pdl:pdl-api"
    override val pdlUrl = "https://pdl-api.prod-fss-pub.nais.io/graphql"

    override val skjermingScope = "prod-gcp:nom:skjermede-personer-pip"
    override val skjermingUrl = "https://skjermede-personer-pip.intern.nav.no"

    override val tiltakshistorikkScope = "prod-gcp:team-mulighetsrommet:tiltakshistorikk"
    override val tiltakshistorikkUrl = "http://tiltakshistorikk.team-mulighetsrommet"

    override val utbetalingScope = "prod-gcp:helved:utsjekk"
    override val utbetalingUrl = "http://utsjekk.helved"

    override val helvedSimuleringScope = HelvedSimuleringKonfigurasjon.Prod.scope
    override val helvedSimuleringUrl = HelvedSimuleringKonfigurasjon.Prod.url

    override val dokarkivScope = "prod-fss:teamdokumenthandtering:dokarkiv"
    override val dokarkivUrl = "https://dokarkiv.prod-fss-pub.nais.io"

    override val dokdistScope = "prod-fss:teamdokumenthandtering:dokdistfordeling"
    override val dokdistUrl = "https://dokdistfordeling.prod-fss-pub.nais.io"

    override val pdfgenrsUrl = "http://tiltakspenger-pdfgenrs"

    override val datadelingScope = "prod-gcp:tpts:tiltakspenger-datadeling"
    override val datadelingUrl = "http://tiltakspenger-datadeling"

    override val meldekortApiScope = "prod-gcp:tpts:tiltakspenger-meldekort-api"
    override val meldekortApiUrl = "http://tiltakspenger-meldekort-api"

    override val soknadApiScope = "prod-gcp:tpts:tiltakspenger-soknad-api"
    override val soknadApiUrl = "http://tiltakspenger-soknad-api"

    override val aoKontorScope = "prod-gcp.dab.ao-oppfolgingskontor"
    override val aoKontorUrl = "http://ao-oppfolgingskontor.dab"

    override val oppgaveScope = "prod-fss:oppgavehandtering:oppgave"
    override val oppgaveUrl = "https://oppgave.prod-fss-pub.nais.io"

    override val sokosUtbetaldataScope = "prod-fss:okonomi:sokos-utbetaldata"
    override val sokosUtbetaldataUrl = "https://sokos-utbetaldata.prod-fss-pub.nais.io"

    override val ungSakScope = "prod-gcp:k9saksbehandling:ung-sak"
    override val ungSakUrl = "http://ung-sak.k9saksbehandling"

    override val tilgangsmaskinenUrl = "http://populasjonstilgangskontroll.tilgangsmaskin"
    override val tilgangsmaskinenScope = "api://prod-gcp.tilgangsmaskin.populasjonstilgangskontroll/.default"

    override val entraProxyUrl = "http://entra-proxy.sikkerhetstjenesten"
    override val entraProxyScope = "api://prod-gcp.sikkerhetstjenesten.entra-proxy/.default"

    override val tiltakspengerArenaUrl = "https://tiltakspenger-arena.prod-fss-pub.nais.io"
    override val tiltakspengerArenaScope = "prod-fss:tpts:tiltakspenger-arena"

    override val dpDatadelingUrl = "http://dp-datadeling.teamdagpenger"
    override val dpDatadelingScope = "api://prod-gcp.teamdagpenger.dp-datadeling/.default"

    override val safUrl = "https://saf.prod-fss-pub.nais.io"
    override val safScope = "api://prod-fss.teamdokumenthandtering.saf/.default"

    override val kabalScope = "api://prod-gcp.klage.kabal-api/.default"
    override val kabalUrl = "https://kabal-api.intern.nav.no"

    override val arenaTiltaksdeltakerTopic = "teamarenanais.aapen-arena-tiltakdeltakerendret-v1-p"
    override val kometTiltaksdeltakerTopic = "amt.deltaker-v1"
    override val teamTiltakTiltaksdeltakerTopic = "arbeidsgiver.tiltak-avtale-hendelse-compact"
    override val leesahTopic = "pdl.leesah-v1"
    override val aktorV2Topic = "pdl.aktor-v2"
    override val identhendelseTopic = "tpts.identhendelse-v1"
    override val tilbakekrevingTopic = "tilbake.privat-tilbakekreving-tiltakspenger"
    override val utbetalingTopic = "tpts.utbetaling-v1"
    override val helvedStatusTopic = "helved.status.v1"
    override val oppdragsversjonForNyeSaker = Oppdragsversjon.V2
    override val saksnummerGenerator = SaksnummerGenerator.Prod
    override val utbetalingerFølgesOppFra: LocalDateTime? = null
    override val tilbakekrevingshendelsePolicy = TilbakekrevingshendelsePolicy.BeholdAlle

    override val leesahAvroSerializablePackage = "no.nav.person.pdl.leesah"
    override val aktorV2AvroSerializablePackage = "no.nav.person.pdl.aktor.v2"

    override val saksbehandlingFrontendUrl = "https://tiltakspenger-saksbehandling.ansatt.nav.no"
    override val gcpProsjektId = "tpts-prod-b5ff"
}
