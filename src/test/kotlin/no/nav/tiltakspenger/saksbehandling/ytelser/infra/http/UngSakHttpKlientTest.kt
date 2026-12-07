package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http

import arrow.core.right
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.AccessToken
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.transport.FakeHttpTransport
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.UngSakHttpKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.UngSakVedtaksResponse
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class UngSakHttpKlientTest {
    private val baseUrl = "http://ung-sak.test"
    private val correlationId = CorrelationId.generate()

    private val fnr = Fnr.random()
    private val periode = Periode(
        fraOgMed = LocalDate.of(2024, 1, 1),
        tilOgMed = LocalDate.of(2024, 1, 31),
    )

    private val authTokenProvider = object : AuthTokenProvider {
        override suspend fun hentToken(skipCache: Boolean) = AccessToken("token", Instant.MAX)
    }

    private fun client(
        transport: FakeHttpTransport,
        meterRegistry: MeterRegistry = SimpleMeterRegistry(),
    ) = UngSakHttpKlient(
        baseUrl = baseUrl,
        meterRegistry = meterRegistry,
        authTokenProvider = authTokenProvider,
        clock = ObjectMother.clock,
        transport = transport,
    )

    @Test
    fun `bygger default HttpKlient når httpKlient ikke sendes inn`() {
        UngSakHttpKlient(
            baseUrl = baseUrl,
            meterRegistry = SimpleMeterRegistry(),
            authTokenProvider = authTokenProvider,
            clock = ObjectMother.clock,
        )
    }

    @Test
    fun `henter vedtak - AKTIVITETSPENGER og UNGDOMSPROGRAMYTELSE blir Kjent`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 8),
                        tilOgMed = LocalDate.of(2024, 1, 19),
                    ),
                ),
            ),
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.UNGDOMSPROGRAMYTELSE,
                kildetekst = "UNGDOMSPROGRAMYTELSE",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 2),
                        tilOgMed = LocalDate.of(2024, 1, 22),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                json = """
                    {
                        "vedtak": [
                            {
                                "ytelse": "AKTIVITETSPENGER",
                                "saksnummer": "SAK1",
                                "vedtakReferanse": "11111111-1111-1111-1111-111111111111",
                                "vedtattTidspunkt": "2024-01-05T12:00:00+01:00",
                                "perioder": [
                                    {
                                        "fom": "2024-01-08",
                                        "tom": "2024-01-19",
                                        "dagsats": 800,
                                        "beløp": 8000
                                    }
                                ]
                            },
                            {
                                "ytelse": "UNGDOMSPROGRAMYTELSE",
                                "saksnummer": "SAK2",
                                "vedtakReferanse": "22222222-2222-2222-2222-222222222222",
                                "vedtattTidspunkt": "2024-01-04T09:30:00+01:00",
                                "perioder": [
                                    {
                                        "fom": "2024-01-02",
                                        "tom": "2024-01-22",
                                        "dagsats": null,
                                        "beløp": null
                                    }
                                ]
                            }
                        ]
                    }
                """.trimIndent(),
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }

        transport.mottatteKall.single().also { kall ->
            kall.metode shouldBe "POST"
            kall.uri.toString() shouldBe "$baseUrl/ung/sak/api/ekstern/ytelse/v1/vedtak"
        }
    }

    @Test
    fun `henter vedtak - uventet status gir Left`() {
        val transport = FakeHttpTransport().apply { leggIKøStatus(statusCode = 500, body = "feil", contentType = "text/plain") }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId).also { resultat ->
                resultat.isLeft() shouldBe true
            }
        }
    }

    @Test
    fun `henter vedtak - sender ident, fom og tom i body`() {
        val transport = FakeHttpTransport().apply { leggIKøJson(dto = UngSakVedtaksResponse(vedtak = emptyList())) }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId)
        }

        transport.mottatteKall.single().also { kall ->
            kall.bodyTekst shouldEqualJson """
                {
                    "ident": "${fnr.verdi}",
                    "fom": "2024-01-01",
                    "tom": "2024-01-31"
                }
            """.trimIndent()
        }
    }

    @Test
    fun `henter vedtak - ukjent kode blir Ukjent og telles`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Ukjent(
                kildetekst = "NY_YTELSE",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 8),
                        tilOgMed = LocalDate.of(2024, 1, 19),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(
                    vedtak = listOf(
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "NY_YTELSE",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-08",
                                    tom = "2024-01-19",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        val meterRegistry = SimpleMeterRegistry()

        runTest {
            client(transport, meterRegistry).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }

        fun antall(årsak: String) =
            meterRegistry.get("tpts_saksbehandlingapi_ungsak_ukjente_ytelser").tag("ytelsestype", årsak).counter().count()

        antall("NY_YTELSE") shouldBe 1.0
    }

    @Test
    fun `henter vedtak - kjente koder telles ikke`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 8),
                        tilOgMed = LocalDate.of(2024, 1, 19),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(
                    vedtak = listOf(
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-08",
                                    tom = "2024-01-19",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        val meterRegistry = SimpleMeterRegistry()

        runTest {
            client(transport, meterRegistry).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }

        meterRegistry.find("tpts_saksbehandlingapi_ungsak_ukjente_ytelser").counter() shouldBe null
    }

    @Test
    fun `henter vedtak - klipper perioder til søkeperioden`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 1),
                        tilOgMed = LocalDate.of(2024, 1, 31),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(
                    vedtak = listOf(
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2023-12-01",
                                    tom = "2024-02-27",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - slår sammen perioder med samme kode på tvers av vedtak`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 1),
                        tilOgMed = LocalDate.of(2024, 1, 31),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(
                    vedtak = listOf(
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-01",
                                    tom = "2024-01-15",
                                ),
                            ),
                        ),
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-13",
                                    tom = "2024-01-31",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - slår sammen tilstøtende perioder når dagsatsen endres`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 1),
                        tilOgMed = LocalDate.of(2024, 1, 31),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                json = """
                    {
                        "vedtak": [
                            {
                                "ytelse": "AKTIVITETSPENGER",
                                "perioder": [
                                    {
                                        "fom": "2024-01-01",
                                        "tom": "2024-01-15",
                                        "dagsats": 800
                                    },
                                    {
                                        "fom": "2024-01-16",
                                        "tom": "2024-01-31",
                                        "dagsats": 850
                                    }
                                ]
                            }
                        ]
                    }
                """.trimIndent(),
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - beholder hull mellom perioder`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 1),
                        tilOgMed = LocalDate.of(2024, 1, 15),
                    ),
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 18),
                        tilOgMed = LocalDate.of(2024, 1, 31),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(
                    vedtak = listOf(
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-01",
                                    tom = "2024-01-15",
                                ),
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-18",
                                    tom = "2024-01-31",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - ytelse helt utenfor søkeperioden droppes`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2024, 1, 8),
                        tilOgMed = LocalDate.of(2024, 1, 19),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(
                    vedtak = listOf(
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-01-08",
                                    tom = "2024-01-19",
                                ),
                            ),
                        ),
                        UngSakVedtaksResponse.UngSakVedtaksResponseBody(
                            ytelse = "UNGDOMSPROGRAMYTELSE",
                            perioder = listOf(
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2023-12-30",
                                    tom = "2023-12-31",
                                ),
                                UngSakVedtaksResponse.Vedtaksperiode(
                                    fom = "2024-02-01",
                                    tom = "2024-02-02",
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - toDomain feiler ved ugyldig dato`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                json = """
                    {
                        "vedtak": [
                            {
                                "ytelse": "AKTIVITETSPENGER",
                                "saksnummer": "SAK1",
                                "vedtakReferanse": "11111111-1111-1111-1111-111111111111",
                                "vedtattTidspunkt": "2024-01-05T12:00:00+01:00",
                                "perioder": [
                                    {
                                        "fom": "ABC",
                                        "tom": "2024-01-19",
                                        "dagsats": 800,
                                        "beløp": 8000
                                    }
                                ]
                            }
                        ]
                    }
                """.trimIndent(),
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId).also { resultat ->
                resultat.isLeft() shouldBe true
                resultat.mapLeft { feil ->
                    val deserialiseringsfeil = feil.shouldBeInstanceOf<HttpKlientError.DeserializationError>()
                    deserialiseringsfeil.metadata.rawResponseString.shouldNotBeNull() shouldContain "ABC"
                    deserialiseringsfeil.throwable.stackTraceToString() shouldNotContain "ABC"
                }
            }
        }
    }

    @Test
    fun `henter vedtak - tom vedtaksliste gir tom liste`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = emptyList()

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtaksResponse(vedtak = emptyList()),
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - svar som ikke er gyldig JSON gir Left`() {
        val transport = FakeHttpTransport().apply { leggIKøStatus(statusCode = 200, body = "feil", contentType = "text/plain") }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId).also { resultat ->
                resultat.isLeft() shouldBe true
                resultat.mapLeft { feil ->
                    feil.shouldBeInstanceOf<HttpKlientError.DeserializationError>()
                }
            }
        }
    }
}
