package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak

import arrow.core.Either
import arrow.core.flatMap
import io.micrometer.core.instrument.MeterRegistry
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
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.request.UngSakHentVedtakJsonRequest
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.UngSakVedtakJsonResponse
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.tellUkjenteYtelsestyperFraUngSak
import java.net.URI
import java.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Klient mot ung-sak (Team sykdom i familien) for å hente vedtak om aktivitetspenger og ungdomsprogramytelsen.
 *
 * Kildekode: https://github.com/navikt/ung-sak
 * Kontrakt: POST /ung/sak/api/ekstern/ytelse/v1/vedtak i https://github.com/navikt/ung-sak/blob/master/web/src/main/java/no/nav/ung/sak/web/app/tjenester/ekstern/ytelse/EksternYtelseRestTjeneste.java
 * Dokumentasjon: -
 * API-spec: https://ung.intern.dev.nav.no/ung/sak/swagger/#/ekstern/hentVedtak eller https://github.com/navikt/ung-sak/blob/master/web/src/main/resources/openapi-ts-client/ung-sak.openapi.json
 * Slack: #team-sykdom-i-familien
 * Teamkatalog: https://teamkatalogen.nav.no/team/ab88a5cb-8955-4921-afd3-e78caf14c694
 *
 * Tidsbudsjett: ett forsøk med 3 s oppkobling og 6 s svar gir verste tilfelle 9 s per kall.
 * Vi kaller tjenesten synkront når saksbehandlingen henter saksopplysninger, så grensene må være stramme for å begrense ventetiden.
 * Ung-sak slår selv opp historiske aktør-ID-er, så klienten sender bare ett kall per person.
 * Klienten bruker ingen generell retry (`Retry.Ingen`), men `HttpKlient` gjør ett ekstra forsøk med ferskt token ved 401 (verste tilfelle opptil 18 s).
 * Tidsgrensene er foreløpige inntil vi har målt responstidene i dev.
 */
class UngSakHttpKlient(
    baseUrl: String,
    private val meterRegistry: MeterRegistry,
    authTokenProvider: AuthTokenProvider,
    connectTimeout: Duration = 3.seconds,
    timeout: Duration = 6.seconds,
    clock: Clock,
    transport: HttpTransport = JavaHttpTransport(connectTimeout = connectTimeout),
) : UngSakKlient {

    private val httpKlient: HttpKlient = HttpKlient(
        clock = clock,
        config = HttpKlientConfig(
            timeout = timeout,
            auth = KlientAuth.System(authTokenProvider),
            uriSynlighet = UriSynlighet.VanligLogg,
        ),
        transport = transport,
    )

    private val uri = URI.create("$baseUrl/ung/sak/api/ekstern/ytelse/v1/vedtak")

    override suspend fun hentYtelserFraUngSak(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<HttpKlientError, List<Ytelse>> {
        val jsonPayload = serialize(
            UngSakHentVedtakJsonRequest(
                ident = fnr.verdi,
                fom = periode.fraOgMed,
                tom = periode.tilOgMed,
            ),
        )

        return httpKlient.postJson<UngSakVedtakJsonResponse>(
            uri = uri,
            // ung-sak (https://github.com/navikt/ung-sak) forventer "Nav-Callid", se https://github.com/navikt/k9-felles
            headere = listOf(NavHeadere.navCallid(verdi = correlationId.toString())),
            body = SerialisertJson(jsonPayload),
            godta = Statusregel.Eksakt(200),
        ).onRight { response ->
            // Teller ukjente ytelsestyper før toDomain slik at vi fanger dem også hvis mappingen feiler.
            // Telleren brukes bare som signal på at en ukjent type har forekommet, ikke til eksakt antall.
            meterRegistry.tellUkjenteYtelsestyperFraUngSak(
                ytelsestyper = response.body.vedtak.map { ungSakVedtakJsonResponseBody ->
                    ungSakVedtakJsonResponseBody.ytelse
                },
            )
        }.flatMap { response ->
            response.tryMap { it.toDomain(periode) }
        }.mapLeft { klientError ->
            klientError.utenVedtaksinformasjonIVanligLogg()
        }
    }

    /**
     * Svaret fra ung-sak viser hvilke ytelser personen har vedtak om og i hvilke perioder, og skal derfor aldri havne i vanlig logg.
     * Svaret i `body` og `rawResponseString` går bare til sikkerlogg via `loggFeil`, og beholdes for feilsøking.
     * Unntaket går derimot til vanlig logg som `cause`, og meldingen kan sitere verdier fra svaret.
     * Det byttes derfor ut med et unntak som bare navngir typen.
     */
    private fun HttpKlientError.utenVedtaksinformasjonIVanligLogg(): HttpKlientError =
        when (this) {
            is HttpKlientError.DeserializationError -> copy(
                throwable = IllegalStateException(
                    "${throwable::class.simpleName} ved deserialisering av svar fra ung-sak. " +
                        "Meldingen er fjernet fordi den kan inneholde vedtaksinformasjon; se responsen i sikkerlogg.",
                ),
            )

            is HttpKlientError.UventetStatus,
            is HttpKlientError.IngenRespons,
            is HttpKlientError.RequestIkkeSendt,
            -> this
        }
}
