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
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.UngSakVedtakJsonResponse
import org.junit.jupiter.api.Test
import java.io.IOException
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
        authTokenProvider: AuthTokenProvider = this.authTokenProvider,
    ) = UngSakHttpKlient(
        baseUrl = baseUrl,
        meterRegistry = meterRegistry,
        authTokenProvider = authTokenProvider,
        clock = ObjectMother.clock,
        transport = transport,
    )

    @Test
    fun `bygger default JavaHttpTransport når transport ikke sendes inn`() {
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
            kall.request.headers().firstValue("Nav-Callid").get() shouldBe correlationId.value
        }
    }

    @Test
    fun `henter vedtak - uventet status gir Left med UventetStatus og statuskode`() {
        val transport = FakeHttpTransport().apply { leggIKøStatus(statusCode = 500, body = "feil", contentType = "text/plain") }

        runTest {
            val feil = client(transport).hentYtelserFraUngSak(fnr, periode, correlationId)
                .leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<HttpKlientError.UventetStatus>()

            feil.statusCode shouldBe 500
        }
    }

    @Test
    fun `henter vedtak - nettverksfeil gir Left med IngenRespons`() {
        val transport = FakeHttpTransport().apply { leggIKøKast(IOException("forbindelsen ble brutt")) }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId)
                .leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<HttpKlientError.IngenRespons>()
        }
    }

    @Test
    fun `henter vedtak - feil ved henting av token gir Left med RequestIkkeSendt uten at kallet sendes`() {
        val transport = FakeHttpTransport()
        val feilendeAuth = object : AuthTokenProvider {
            override suspend fun hentToken(skipCache: Boolean): AccessToken = throw IllegalStateException("ingen token")
        }

        runTest {
            client(transport, authTokenProvider = feilendeAuth).hentYtelserFraUngSak(fnr, periode, correlationId)
                .leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<HttpKlientError.RequestIkkeSendt>()
        }

        transport.mottatteKall shouldBe emptyList()
    }

    @Test
    fun `henter vedtak - sender ident, fom og tom i body`() {
        val transport = FakeHttpTransport().apply { leggIKøJson(dto = UngSakVedtakJsonResponse(vedtak = emptyList())) }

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
                UngSakVedtakJsonResponse(
                    vedtak = listOf(
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "NY_YTELSE",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 8),
                                    tom = LocalDate.of(2024, 1, 19),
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
                UngSakVedtakJsonResponse(
                    vedtak = listOf(
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 8),
                                    tom = LocalDate.of(2024, 1, 19),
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
    fun `henter vedtak - klipper ikke perioder til søkeperioden`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2023, 12, 1),
                        tilOgMed = LocalDate.of(2024, 2, 27),
                    ),
                ),
            ),
        )

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtakJsonResponse(
                    vedtak = listOf(
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2023, 12, 1),
                                    tom = LocalDate.of(2024, 2, 27),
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
                UngSakVedtakJsonResponse(
                    vedtak = listOf(
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 1),
                                    tom = LocalDate.of(2024, 1, 15),
                                ),
                            ),
                        ),
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 13),
                                    tom = LocalDate.of(2024, 1, 31),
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
                UngSakVedtakJsonResponse(
                    vedtak = listOf(
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 1),
                                    tom = LocalDate.of(2024, 1, 15),
                                ),
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 18),
                                    tom = LocalDate.of(2024, 1, 31),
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
                UngSakVedtakJsonResponse(
                    vedtak = listOf(
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "AKTIVITETSPENGER",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 1, 8),
                                    tom = LocalDate.of(2024, 1, 19),
                                ),
                            ),
                        ),
                        UngSakVedtakJsonResponse.UngSakVedtakJsonResponseBody(
                            ytelse = "UNGDOMSPROGRAMYTELSE",
                            perioder = listOf(
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2023, 12, 30),
                                    tom = LocalDate.of(2023, 12, 31),
                                ),
                                UngSakVedtakJsonResponse.Rettighetsperiode(
                                    fom = LocalDate.of(2024, 2, 1),
                                    tom = LocalDate.of(2024, 2, 2),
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
    fun `henter vedtak - slår sammen tilstøtende perioder før overlappsfiltrering slik at tilstøtende del utenfor søkeperioden blir med`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2023, 12, 1),
                        tilOgMed = LocalDate.of(2024, 1, 18),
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
                                        "fom": "2023-12-01",
                                        "tom": "2023-12-31",
                                        "dagsats": 800,
                                        "beløp": 8000
                                    },
                                    {
                                        "fom": "2024-01-01",
                                        "tom": "2024-01-18",
                                        "dagsats": 850,
                                        "beløp": 8500
                                    }
                                ]
                            }
                        ]
                    }
                """.trimIndent(),
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - filtrerer bort atskilte perioder uten overlapp på samme ytelse`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = listOf(
            Ytelse.Kjent(
                ytelsetype = Ytelsetype.UNGDOMSPROGRAMYTELSE,
                kildetekst = "UNGDOMSPROGRAMYTELSE",
                perioder = listOf(
                    Periode(
                        fraOgMed = LocalDate.of(2023, 5, 20),
                        tilOgMed = LocalDate.of(2025, 1, 18),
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
                                "ytelse": "UNGDOMSPROGRAMYTELSE",
                                "saksnummer": "SAK1",
                                "vedtakReferanse": "11111111-1111-1111-1111-111111111111",
                                "vedtattTidspunkt": "2024-01-05T12:00:00+01:00",
                                "perioder": [
                                    {
                                        "fom": "2023-05-20",
                                        "tom": "2025-01-18",
                                        "dagsats": 800,
                                        "beløp": 8000
                                    },
                                    {
                                        "fom": "2022-05-20",
                                        "tom": "2022-08-18",
                                        "dagsats": 800,
                                        "beløp": 8000
                                    },
                                    {
                                        "fom": "2022-09-20",
                                        "tom": "2022-10-18",
                                        "dagsats": 800,
                                        "beløp": 8000
                                    }
                                ]
                            }
                        ]
                    }
                """.trimIndent(),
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
    fun `henter vedtak - toDomain feiler når fom er etter tom uten vedtaksinformasjon i unntaket`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                json = """
                    {
                        "vedtak": [
                            {
                                "ytelse": "AKTIVITETSPENGER",
                                "perioder": [
                                    {
                                        "fom": "2024-01-20",
                                        "tom": "2024-01-10"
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
            val deserialiseringsfeil = client(transport).hentYtelserFraUngSak(fnr, periode, correlationId)
                .leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<HttpKlientError.DeserializationError>()

            deserialiseringsfeil.metadata.rawResponseString.shouldNotBeNull() shouldContain "2024-01-20"
            deserialiseringsfeil.throwable.stackTraceToString() shouldNotContain "2024-01-20"
            deserialiseringsfeil.throwable.stackTraceToString() shouldNotContain "2024-01-10"
            deserialiseringsfeil.throwable.cause shouldBe null
        }
    }

    @Test
    fun `henter vedtak - tom vedtaksliste gir tom liste`() {
        val forventedeYtelserFraUngSak: List<Ytelse> = emptyList()

        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                UngSakVedtakJsonResponse(vedtak = emptyList()),
                statusCode = 200,
            )
        }

        runTest {
            client(transport).hentYtelserFraUngSak(fnr, periode, correlationId) shouldBe forventedeYtelserFraUngSak.right()
        }
    }

    @Test
    fun `henter vedtak - svar som ikke er gyldig JSON gir Left uten rådata i unntaket`() {
        val transport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 200, body = "HEMMELIG_FEIL", contentType = "text/plain")
        }

        runTest {
            val deserialiseringsfeil = client(transport).hentYtelserFraUngSak(fnr, periode, correlationId)
                .leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<HttpKlientError.DeserializationError>()

            deserialiseringsfeil.metadata.rawResponseString.shouldNotBeNull() shouldContain "HEMMELIG_FEIL"
            deserialiseringsfeil.throwable.stackTraceToString() shouldNotContain "HEMMELIG_FEIL"
            deserialiseringsfeil.throwable.cause shouldBe null
        }
    }

    @Test
    fun `henter vedtak - Jackson-deserialiseringsfeil lekker ikke vedtaksinformasjon i unntaket`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                json = """{"vedtak": "HEMMELIG_YTELSE"}""",
                statusCode = 200,
            )
        }

        runTest {
            val deserialiseringsfeil = client(transport).hentYtelserFraUngSak(fnr, periode, correlationId)
                .leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<HttpKlientError.DeserializationError>()

            deserialiseringsfeil.metadata.rawResponseString.shouldNotBeNull() shouldContain "HEMMELIG_YTELSE"
            deserialiseringsfeil.throwable.stackTraceToString() shouldNotContain "HEMMELIG_YTELSE"
            deserialiseringsfeil.throwable.cause shouldBe null
        }
    }
}
