package no.nav.tiltakspenger.saksbehandling.klage.infra.http

import arrow.core.Either
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.HttpKlientResponse
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.transport.FakeHttpTransport
import no.nav.tiltakspenger.saksbehandling.fixedClock
import no.nav.tiltakspenger.saksbehandling.journalføring.JournalpostId
import no.nav.tiltakspenger.saksbehandling.klage.domene.oppretthold.tilOversendtKlageTilKabalMetadata
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

class KabalHttpClientTest {
    private val authTokenProvider = object : AuthTokenProvider {
        override suspend fun hentToken(skipCache: Boolean) = ObjectMother.accessToken()
    }

    @Test
    fun `håndterer ok request`() = runTest {
        val fakeTransport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 200, body = "", contentType = "application/json")
        }
        val kabalclient = KabalHttpClient(
            baseUrl = "http://kabal.test",
            clock = fixedClock,
            authTokenProvider = authTokenProvider,
            transport = fakeTransport,
        )

        val klagebehandling = ObjectMother.opprettholdtKlagebehandlingKlarForOversendelse()
        val resultat = kabalclient.oversend(
            klagebehandling = klagebehandling,
            journalpostIdVedtak = JournalpostId("journalpost-vedtak-1"),
        )

        val response = resultat.shouldBeInstanceOf<Either.Right<HttpKlientResponse<Unit>>>().value
        response.statusCode shouldBe 200
        response.body shouldBe Unit
        val metadata = response.metadata.tilOversendtKlageTilKabalMetadata(clock = fixedClock)
        metadata.statusKode shouldBe 200
        metadata.response shouldBe ""
        metadata.oversendtTidspunkt shouldBe nå(fixedClock)
        // request lagres som maskert rå-request; body-en skal fortsatt være med.
        response.rawRequestString shouldContain """"kildeReferanse":"${klagebehandling.id}""""
        response.rawRequestString shouldContain "Authorization: ***"
        fakeTransport.mottatteKall.single().uri.path shouldBe "/api/oversendelse/v4/sak"
    }

    @Test
    fun `returnerer feil for uventet statuskode`() = runTest {
        val fakeTransport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 400, body = """{"message":"bad request"}""", contentType = "application/json")
        }
        val kabalclient = KabalHttpClient(
            baseUrl = "http://kabal.test",
            clock = fixedClock,
            authTokenProvider = authTokenProvider,
            transport = fakeTransport,
        )

        val klagebehandling = ObjectMother.opprettholdtKlagebehandlingKlarForOversendelse()
        val resultat = kabalclient.oversend(
            klagebehandling = klagebehandling,
            journalpostIdVedtak = JournalpostId("journalpost-vedtak-1"),
        )

        val feil = resultat.shouldBeInstanceOf<Either.Left<HttpKlientError>>().value
        val responsFeil = feil.shouldBeInstanceOf<HttpKlientError.ResponsMottatt>()
        responsFeil.statusCode shouldBe 400
        responsFeil.body shouldBe """{"message":"bad request"}"""

        // Domenet bygger metadataen fra feilen (mappingen ligger på Metadata-typen).
        val metadata = responsFeil.tilOversendtKlageTilKabalMetadata(clock = fixedClock)
        metadata.statusKode shouldBe 400
        metadata.response shouldBe """{"message":"bad request"}"""
        metadata.oversendtTidspunkt shouldBe nå(fixedClock)
    }

    @Test
    fun `returnerer feil ved transportfeil`() = runTest {
        val fakeTransport = FakeHttpTransport().apply {
            leggIKøException(IllegalStateException("boom"))
        }
        val kabalclient = KabalHttpClient(
            baseUrl = "http://example.com",
            clock = fixedClock,
            authTokenProvider = authTokenProvider,
            transport = fakeTransport,
        )

        val klagebehandling = ObjectMother.opprettholdtKlagebehandlingKlarForOversendelse()
        val resultat = kabalclient.oversend(
            klagebehandling = klagebehandling,
            journalpostIdVedtak = JournalpostId("journalpost-vedtak-1"),
        )

        val feil = resultat.shouldBeInstanceOf<Either.Left<HttpKlientError>>().value
        feil.shouldBeInstanceOf<HttpKlientError.IngenRespons>()
    }

    @Test
    fun `kan opprettes med standardtransport`() {
        KabalHttpClient(
            baseUrl = "http://example.com",
            clock = fixedClock,
            authTokenProvider = authTokenProvider,
        )
    }
}
