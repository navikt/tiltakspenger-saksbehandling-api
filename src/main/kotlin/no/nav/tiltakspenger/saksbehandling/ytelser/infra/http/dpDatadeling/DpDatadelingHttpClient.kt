package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.dpDatadeling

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
import no.nav.tiltakspenger.libs.periode.Overlapp
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeopplysninger
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.DagpengerKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import java.net.URI
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Klient mot dp-datadeling for å hente rettighetsperiodene og søknadene om dagpenger fra sakene i ny dagpengeløsning.
 * Vi har foreløpig bare tilgang til sakene, og ikke til `/perioder`, som også har periodene fra Arena og ytelsetypen.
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

    // Søknadene er bare med når de bes om, og ø-en i include-verdien må prosentkodes.
    private val sakerMedSøknaderUri = URI.create("$baseUrl/dagpenger/datadeling/v1/saker?include=s%C3%B8knader")

    /**
     * Sakene avgrenses ikke på dato, så vi filtrerer rettighetsperiodene på [periode] selv.
     */
    override suspend fun hentDagpenger(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, Dagpengeopplysninger> {
        val jsonPayload = serialize(
            // dp-datadeling krever fraOgMedDato, men ser bort fra datoene når den henter saker.
            SakerRequest(personIdent = fnr.verdi, fraOgMedDato = periode.fraOgMed),
        )
        return httpKlient.postJson<List<SakDto>>(
            uri = sakerMedSøknaderUri,
            body = SerialisertJson(jsonPayload),
            headere = listOf(NavHeadere.navCallId(correlationId.value)),
            godta = Statusregel.Eksakt(200),
        )
            // En ukjent tilstand blir en typet feil i stedet for en ukontrollert exception.
            .flatMap { response -> response.tryMap { saker -> saker.toDomain(periode) } }
    }
}

private data class SakerRequest(
    val personIdent: String,
    val fraOgMedDato: LocalDate,
) {
    override fun toString(): String = "SakerRequest(personIdent=***, fraOgMedDato=$fraOgMedDato)"
}

private fun List<SakDto>.toDomain(periode: Periode): Dagpengeopplysninger = Dagpengeopplysninger(
    perioder = flatMap { it.rettighetsperioder.orEmpty() }
        .map { it.toDomain() }
        .filter { it.overlapperMed(periode) != Overlapp.Nei },
    søknader = flatMap { it.søknader.orEmpty() }.map { it.toDomain() },
)

/**
 * Vi bruker bare rettighetsperiodene og søknadene, og ser bort fra resten av saken.
 * En sak som er til behandling har ingen rettighetsperioder.
 * Kun ment brukt av testene utenfor denne fila.
 */
data class SakDto(
    val rettighetsperioder: List<RettighetsperiodeDto>?,
    val søknader: List<DagpengesøknadDto>?,
)

/**
 * Sakene oppgir ikke ytelsetypen.
 * Kun ment brukt av testene utenfor denne fila.
 */
data class RettighetsperiodeDto(
    val fraOgMed: LocalDate,
    val tilOgMed: LocalDate?,
    val harRett: Boolean,
) {
    fun toDomain(): Dagpengeperiode = Dagpengeperiode(
        fraOgMed = fraOgMed,
        tilOgMed = tilOgMed,
        ytelsetype = null,
        kilde = Dagpengeperiode.Kilde.DP_SAK,
        harRett = harRett,
    )
}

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
