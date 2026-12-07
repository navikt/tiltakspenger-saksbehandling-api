package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak

import arrow.core.Either
import arrow.core.flatMap
import io.micrometer.core.instrument.MeterRegistry
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.infra.HttpKlient
import no.nav.tiltakspenger.libs.httpklient.infra.HttpKlientConfig
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.kall.KlientAuth
import no.nav.tiltakspenger.libs.httpklient.infra.kall.SerialisertJson
import no.nav.tiltakspenger.libs.httpklient.infra.kall.Statusregel
import no.nav.tiltakspenger.libs.httpklient.infra.transport.HttpTransport
import no.nav.tiltakspenger.libs.httpklient.infra.transport.JavaHttpTransport
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.request.UngSakHentVedtaksinformasjonRequest
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.UngSakVedtaksResponse
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.tellUkjenteYtelsestyperFraUngSak
import java.net.URI
import java.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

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
            UngSakHentVedtaksinformasjonRequest(
                ident = fnr.verdi,
                fom = periode.fraOgMed,
                tom = periode.tilOgMed,
            ),
        )

        return httpKlient.postJson<UngSakVedtaksResponse>(
            uri = uri,
            body = SerialisertJson(jsonPayload),
            godta = Statusregel.Eksakt(200),
        ).onRight { response ->
            meterRegistry.tellUkjenteYtelsestyperFraUngSak(
                response.body.vedtak.map { vedtaksResponseBody ->
                    vedtaksResponseBody.ytelse
                },
            )
        }.flatMap { response ->
            response.body.toDomain(periode).mapLeft { throwable ->
                HttpKlientError.DeserializationError(
                    throwable = throwable,
                    body = response.rawResponseString,
                    statusCode = response.statusCode,
                    metadata = response.metadata,
                )
            }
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

            else -> this
        }
}
