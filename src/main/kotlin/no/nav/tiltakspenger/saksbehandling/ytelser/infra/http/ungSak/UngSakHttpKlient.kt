package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak

import arrow.core.Either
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
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.ArenaTPVedtakDto
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.VedtakRequest
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakClient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.request.UngSakHentVedtaksinformasjonRequest
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.UngSakVedtaksResponse
import java.net.URI
import java.time.Clock
import java.time.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class UngSakHttpKlient(
    baseUrl: String,
    authTokenProvider: AuthTokenProvider,
    connectTimeout: Duration = 3.seconds,
    timeout: Duration = 6.seconds,
    statistikkTimeout: Duration = 180.seconds,
    clock: Clock,
    transport: HttpTransport = JavaHttpTransport(connectTimeout = connectTimeout),
) : UngSakClient{

    private val httpKlient: HttpKlient = HttpKlient(
        clock = clock,
        config = HttpKlientConfig(
            timeout = timeout,
            auth = KlientAuth.System(authTokenProvider),
        ),
        transport = transport,
    )

    private val uri = URI.create("$baseUrl/v1/vedtak")

    override suspend fun hentYtelserFraUngSak(
        fnr: Fnr,
        periode: Periode,
        correlationId: CorrelationId
    ): Either<HttpKlientError, List<Ytelse>> {
        val jsonPayload = serialize(
            UngSakHentVedtaksinformasjonRequest(
                ident = fnr.verdi,
                fom = periode.fraOgMed,
                tom = periode.tilOgMed,
            ),
        )
        return httpKlient.postJson<List<UngSakVedtaksResponse>>(
            uri = uri,
            body = SerialisertJson(jsonPayload),
            godta = Statusregel.Eksakt(200),
        ).map {
            it.body.map(UngSakVedtaksResponse::toDomain)
        }
    }
}

