package no.nav.tiltakspenger.saksbehandling.meldekort.infra.http

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.transport.FakeHttpTransport
import no.nav.tiltakspenger.saksbehandling.fixedClock
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

/**
 * Transporttest for [MeldekortApiHttpClient].
 *
 * Selve mappingen til DTO-en (og dermed payloaden) er uttømmende verifisert i [SakTilMeldekortApiDTOMapperTest], så her fokuserer vi kun på HTTP-flyten:
 *  - Suksessresponser (2xx) returnerer [Unit] som [arrow.core.Either.Right].
 *  - Feilresponser (utenfor 2xx) returnerer en [arrow.core.Either.Left].
 *  - Exceptions ved utsending blir også returnert som [arrow.core.Either.Left].
 *
 * Tilsammen dekker dette alle linjene i [MeldekortApiHttpClient] (verifisert via Kover).
 */
class MeldekortApiHttpClientTest {

    private fun nySak() = ObjectMother.nySakMedVedtak().first

    private fun nyClient(transport: FakeHttpTransport) = MeldekortApiHttpClient(
        baseUrl = "http://meldekort-api.test",
        clock = fixedClock,
        authTokenProvider = object : AuthTokenProvider {
            override suspend fun hentToken(skipCache: Boolean) = ObjectMother.accessToken()
        },
        transport = transport,
    )

    @Test
    fun `2xx-respons gir Right(Unit) og sender Bearer-token og JSON-payload`() = runTest {
        val transport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 202, body = "")
        }

        val result = nyClient(transport).sendSak(nySak())
        result.isRight() shouldBe true

        val kall = transport.mottatteKall.single()
        kall.metode shouldBe "POST"
        kall.uri.path shouldBe "/saksbehandling/sak"
        kall.request.headers().firstValue("Authorization").orElse(null) shouldBe "Bearer token"
        kall.request.headers().firstValue("Content-Type").orElse(null) shouldBe "application/json"
    }

    @Test
    fun `non-2xx respons gir Left`() = runTest {
        val transport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 500, body = "noe feilet")
        }

        val result = nyClient(transport).sendSak(nySak())
        result.isLeft() shouldBe true
    }

    @Test
    fun `exception under utsending gir Left`() = runTest {
        val transport = FakeHttpTransport().apply {
            leggIKøException(IllegalStateException("nettverksfeil"))
        }

        val result = nyClient(transport).sendSak(nySak())
        result.isLeft() shouldBe true
    }

    @Test
    fun `kan opprettes med standardtransport`() {
        MeldekortApiHttpClient(
            baseUrl = "http://meldekort-api.test",
            clock = fixedClock,
            authTokenProvider = object : AuthTokenProvider {
                override suspend fun hentToken(skipCache: Boolean) = ObjectMother.accessToken()
            },
        )
    }
}
