package no.nav.tiltakspenger.saksbehandling.dagpenger.infra.http

import arrow.core.Either
import arrow.core.flatMap
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.UriSynlighet
import no.nav.tiltakspenger.libs.httpklient.infra.HttpKlient
import no.nav.tiltakspenger.libs.httpklient.infra.HttpKlientConfig
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.kall.KlientAuth
import no.nav.tiltakspenger.libs.httpklient.infra.kall.NavHeadere
import no.nav.tiltakspenger.libs.httpklient.infra.kall.SerialisertJson
import no.nav.tiltakspenger.libs.httpklient.infra.kall.Statusregel
import no.nav.tiltakspenger.libs.httpklient.infra.transport.HttpTransport
import no.nav.tiltakspenger.libs.httpklient.infra.transport.JavaHttpTransport
import no.nav.tiltakspenger.libs.httpklient.tryMap
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengesøknad
import java.net.URI
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Klient mot dp-datadeling for å hente periodene bruker har rett til dagpenger, både fra Arena og ny dagpengeløsning.
 * Henter også søknadene om dagpenger fra sakene i ny dagpengeløsning.
 *
 * Kildekode: https://github.com/navikt/dp-datadeling
 * Dokumentasjon: README-en i kildekode-repoet
 * API-spec: https://navikt.github.io/dp-datadeling/openapi.html og https://github.com/navikt/dp-datadeling/blob/main/openapi/src/main/resources/datadeling-api.yaml
 * Slack: #team-dagpenger-datadeling
 * Teamkatalog: - (Team Dagpenger)
 */
class DpDatadelingHttpClient(
    baseUrl: String,
    authTokenProvider: AuthTokenProvider,
    connectTimeout: Duration = 3.seconds,
    timeout: Duration = 6.seconds,
    clock: Clock,
    transport: HttpTransport = JavaHttpTransport(connectTimeout = connectTimeout),
) : DagpengerKlient {
    private val httpKlient: HttpKlient = HttpKlient(
        clock = clock,
        config = HttpKlientConfig(
            timeout = timeout,
            auth = KlientAuth.System(authTokenProvider),
            // Fødselsnummeret sendes i bodyen, så stien inneholder ikke personopplysninger.
            uriSynlighet = UriSynlighet.VanligLogg,
        ),
        transport = transport,
    )

    private val perioderUri = URI.create("$baseUrl/dagpenger/datadeling/v1/perioder")

    // Søknadene er bare med når de bes om, og ø-en i include-verdien må prosentkodes.
    private val sakerMedSøknaderUri = URI.create("$baseUrl/dagpenger/datadeling/v1/saker?include=s%C3%B8knader")

    override suspend fun hentDagpengeperioder(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, List<Dagpengeperiode>> {
        val jsonPayload = serialize(
            DagpengeperioderRequest(
                personIdent = fnr.verdi,
                fraOgMedDato = periode.fraOgMed,
                tilOgMedDato = periode.tilOgMed,
            ),
        )
        return httpKlient.postJson<DagpengeperioderResponse>(
            uri = perioderUri,
            body = SerialisertJson(jsonPayload),
            headere = listOf(NavHeadere.navCallId(correlationId.value)),
            godta = Statusregel.Eksakt(200),
        )
            // En ukjent ytelsetype eller kilde blir en typet feil i stedet for en ukontrollert exception, slik at behandlingen ikke går videre uten at dagpenger er sjekket.
            .flatMap { response -> response.tryMap { body -> body.perioder.map { it.toDomain() } } }
    }

    override suspend fun hentDagpengesøknader(
        fnr: Fnr,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, List<Dagpengesøknad>> {
        val jsonPayload = serialize(
            // dp-datadeling krever fraOgMedDato, men ser bort fra datoene når den henter saker.
            SakerRequest(personIdent = fnr.verdi, fraOgMedDato = LocalDate.EPOCH),
        )
        return httpKlient.postJson<List<SakDto>>(
            uri = sakerMedSøknaderUri,
            body = SerialisertJson(jsonPayload),
            headere = listOf(NavHeadere.navCallId(correlationId.value)),
            godta = Statusregel.Eksakt(200),
        )
            // En ukjent tilstand blir en typet feil i stedet for en ukontrollert exception.
            .flatMap { response -> response.tryMap { saker -> saker.flatMap { it.søknader.orEmpty() }.map { it.toDomain() } } }
    }
}

private data class SakerRequest(
    val personIdent: String,
    val fraOgMedDato: LocalDate,
) {
    override fun toString(): String = "SakerRequest(personIdent=***, fraOgMedDato=$fraOgMedDato)"
}

/**
 * Vi bruker bare søknadene, og ser bort fra resten av saken.
 * Kun ment brukt av testene utenfor denne fila.
 */
data class SakDto(
    val søknader: List<DagpengesøknadDto>?,
)

/** Kun ment brukt av testene utenfor denne fila. */
data class DagpengesøknadDto(
    val soknadId: UUID,
    val innsendt: LocalDateTime,
    val tilstand: String,
    val utfall: String?,
) {
    fun toDomain(): Dagpengesøknad = Dagpengesøknad(
        søknadId = soknadId,
        innsendt = innsendt,
        tilstand = when (tilstand) {
            "Innsendt" -> Dagpengesøknad.Tilstand.INNSENDT
            "UnderBehandling" -> Dagpengesøknad.Tilstand.UNDER_BEHANDLING
            "Ferdig" -> Dagpengesøknad.Tilstand.FERDIG
            "Avbrutt" -> Dagpengesøknad.Tilstand.AVBRUTT
            else -> throw IllegalArgumentException("Ukjent tilstand for dagpengesøknad fra dp-datadeling: $tilstand")
        },
        utfall = utfall,
    )
}

private data class DagpengeperioderRequest(
    val personIdent: String,
    val fraOgMedDato: LocalDate,
    val tilOgMedDato: LocalDate,
) {
    override fun toString(): String = "DagpengeperioderRequest(personIdent=***, fraOgMedDato=$fraOgMedDato, tilOgMedDato=$tilOgMedDato)"
}

/** Kun ment brukt av testene utenfor denne fila. */
data class DagpengeperioderResponse(
    val personIdent: String,
    val perioder: List<DagpengeperiodeDto>,
) {
    override fun toString(): String = "DagpengeperioderResponse(personIdent=***, perioder=$perioder)"
}

/** Kun ment brukt av testene utenfor denne fila. */
data class DagpengeperiodeDto(
    val fraOgMedDato: LocalDate,
    val tilOgMedDato: LocalDate?,
    val ytelseType: String,
    val kilde: String,
) {
    fun toDomain(): Dagpengeperiode = Dagpengeperiode(
        fraOgMed = fraOgMedDato,
        tilOgMed = tilOgMedDato,
        ytelsetype = when (ytelseType) {
            "DAGPENGER_ARBEIDSSOKER_ORDINAER" -> Dagpengeperiode.Ytelsetype.ORDINÆRE_DAGPENGER
            "DAGPENGER_PERMITTERING_ORDINAER" -> Dagpengeperiode.Ytelsetype.PERMITTERING
            "DAGPENGER_PERMITTERING_FISKEINDUSTRI" -> Dagpengeperiode.Ytelsetype.PERMITTERING_FISKEINDUSTRI
            else -> throw IllegalArgumentException("Ukjent ytelseType fra dp-datadeling: $ytelseType")
        },
        kilde = when (kilde) {
            "ARENA" -> Dagpengeperiode.Kilde.ARENA
            "DP_SAK" -> Dagpengeperiode.Kilde.DP_SAK
            else -> throw IllegalArgumentException("Ukjent kilde fra dp-datadeling: $kilde")
        },
    )
}
