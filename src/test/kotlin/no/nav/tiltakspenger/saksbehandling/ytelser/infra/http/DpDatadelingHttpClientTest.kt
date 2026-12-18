package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http

import arrow.core.right
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.AccessToken
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.transport.FakeHttpTransport
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeopplysninger
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.dpDatadeling.DpDatadelingHttpClient
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class DpDatadelingHttpClientTest {
    private val baseUrl = "http://dp-datadeling.test"
    private val correlationId = CorrelationId.generate()
    private val fnr = Fnr.random()
    private val periode = 1.januar(2025) til 31.mars(2025)

    private val authTokenProvider = object : AuthTokenProvider {
        override suspend fun hentToken(skipCache: Boolean) = AccessToken("token", Instant.MAX)
    }

    private fun client(transport: FakeHttpTransport) = DpDatadelingHttpClient(
        baseUrl = baseUrl,
        authTokenProvider = authTokenProvider,
        clock = ObjectMother.clock,
        transport = transport,
    )

    @Test
    fun `bygger default HttpKlient når transport ikke sendes inn`() {
        DpDatadelingHttpClient(
            baseUrl = baseUrl,
            authTokenProvider = authTokenProvider,
            clock = ObjectMother.clock,
        )
    }

    @Test
    fun `200 gir rettighetsperiodene som overlapper perioden og søknadene fra alle sakene, og POSTer personIdent til saker-endepunktet med søknader inkludert`() {
        val ferdig = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val underBehandling = UUID.fromString("22222222-2222-2222-2222-222222222222")
        val innsendt = UUID.fromString("33333333-3333-3333-3333-333333333333")
        val avbrutt = UUID.fromString("44444444-4444-4444-4444-444444444444")
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                """
                [
                  {
                    "status": "Løpende",
                    "sakId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                    "rettighetsperioder": [
                      { "fraOgMed": "2024-06-01", "tilOgMed": "2024-12-31", "harRett": true },
                      { "fraOgMed": "2025-01-01", "tilOgMed": "2025-01-31", "harRett": true },
                      { "fraOgMed": "2025-02-01", "tilOgMed": "2025-02-14", "harRett": false },
                      { "fraOgMed": "2025-02-15", "harRett": true }
                    ],
                    "sistEndret": "2025-01-05T10:00:00",
                    "dagpengeperiode": 52,
                    "søknader": [
                      { "soknadId": "$underBehandling", "innsendt": "2025-02-01T09:30:00", "tilstand": "UnderBehandling" },
                      { "soknadId": "$ferdig", "innsendt": "2025-01-01T09:30:00", "tilstand": "Ferdig", "utfall": "Innvilgelse" }
                    ]
                  },
                  {
                    "status": "Avsluttet",
                    "sakId": "dddddddd-dddd-dddd-dddd-dddddddddddd",
                    "rettighetsperioder": [{ "fraOgMed": "2025-04-01", "tilOgMed": "2025-05-01", "harRett": true }],
                    "sistEndret": "2025-05-02T10:00:00"
                  },
                  { "status": "TilBehandling", "sakId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb" },
                  {
                    "status": "TilBehandling",
                    "sakId": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                    "søknader": [
                      { "soknadId": "$innsendt", "innsendt": "2025-03-01T09:30:00", "tilstand": "Innsendt" },
                      { "soknadId": "$avbrutt", "innsendt": "2024-12-01T09:30:00", "tilstand": "Avbrutt" }
                    ]
                  }
                ]
                """.trimIndent(),
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentDagpenger(fnr, periode, correlationId) shouldBe Dagpengeopplysninger(
                perioder = listOf(
                    dpSakPeriode(1.januar(2025), 31.januar(2025), harRett = true),
                    dpSakPeriode(1.februar(2025), 14.februar(2025), harRett = false),
                    dpSakPeriode(15.februar(2025), null, harRett = true),
                ),
                søknader = listOf(
                    Dagpengesøknad(underBehandling, LocalDateTime.parse("2025-02-01T09:30:00"), Dagpengesøknad.Tilstand.UNDER_BEHANDLING, null),
                    Dagpengesøknad(ferdig, LocalDateTime.parse("2025-01-01T09:30:00"), Dagpengesøknad.Tilstand.FERDIG, "Innvilgelse"),
                    Dagpengesøknad(innsendt, LocalDateTime.parse("2025-03-01T09:30:00"), Dagpengesøknad.Tilstand.INNSENDT, null),
                    Dagpengesøknad(avbrutt, LocalDateTime.parse("2024-12-01T09:30:00"), Dagpengesøknad.Tilstand.AVBRUTT, null),
                ),
            ).right()
        }

        val kall = transport.mottatteKall.single()
        kall.metode shouldBe "POST"
        kall.uri.toString() shouldBe "$baseUrl/dagpenger/datadeling/v1/saker?include=s%C3%B8knader"
        kall.request.headers().allValues("Nav-Call-Id") shouldBe listOf(correlationId.value)
        kall.bodyTekst shouldEqualJson """
            {
              "personIdent": "${fnr.verdi}",
              "fraOgMedDato": "2025-01-01"
            }
        """.trimIndent()
    }

    @Test
    fun `200 uten saker gir verken perioder eller søknader`() {
        val transport = FakeHttpTransport().apply { leggIKøJson("[]", statusCode = 200) }

        runTest {
            client(transport).hentDagpenger(fnr, periode, correlationId) shouldBe Dagpengeopplysninger(emptyList(), emptyList()).right()
        }
    }

    @Test
    fun `ukjent tilstand på søknad gir Left`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                """[{ "status": "TilBehandling", "sakId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "søknader": [{ "soknadId": "${UUID.randomUUID()}", "innsendt": "2025-02-01T09:30:00", "tilstand": "Ukjent" }] }]""",
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentDagpenger(fnr, periode, correlationId).isLeft() shouldBe true
        }
    }

    @Test
    fun `uventet status gir Left`() {
        val transport = FakeHttpTransport().apply { leggIKøStatus(statusCode = 403, body = "feil", contentType = "text/plain") }

        runTest {
            client(transport).hentDagpenger(fnr, periode, correlationId)
                .leftOrNull().shouldBeInstanceOf<HttpKlientError.UventetStatus>().statusCode shouldBe 403
        }
    }

    private fun dpSakPeriode(fraOgMed: LocalDate, tilOgMed: LocalDate?, harRett: Boolean) = Dagpengeperiode(
        fraOgMed = fraOgMed,
        tilOgMed = tilOgMed,
        ytelsetype = null,
        kilde = Dagpengeperiode.Kilde.DP_SAK,
        harRett = harRett,
    )
}
