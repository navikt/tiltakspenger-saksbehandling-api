package no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.infra.http

import arrow.core.right
import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.AccessToken
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.httpklient.infra.transport.FakeHttpTransport
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.KanIkkeHenteOppfølgingskontor
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.KontorTilhørighet
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.KontorType
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.Kontorhistorikk
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.Kontorhistorikk.Kontorhistorikkinnslag
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDateTime

class OppfølgingskontorHttpklientTest {
    private val baseUrl = "http://ao-oppfolgingskontor.test"
    private val fnr = Fnr.random()

    private val authTokenProvider = object : AuthTokenProvider {
        override suspend fun hentToken(skipCache: Boolean) = AccessToken("token", Instant.MAX)
    }

    private fun client(transport: FakeHttpTransport) = OppfølgingskontorHttpklient(
        baseUrl = baseUrl,
        authTokenProvider = authTokenProvider,
        clock = ObjectMother.clock,
        transport = transport,
    )

    private fun transportMed(kontorTilhørighet: KontorTilhørighetDto?) = FakeHttpTransport().apply {
        leggIKøJson(GraphQlResponse(data = GraphQlData(kontorTilhorighet = kontorTilhørighet)))
    }

    private fun dto(
        kontorId: String = "0123",
        kontorNavn: String = "NAV Oslo",
        kontorType: KontorTypeDto = KontorTypeDto.ARBEIDSOPPFOLGING,
    ) = KontorTilhørighetDto(
        kontorId = kontorId,
        kontorNavn = kontorNavn,
        kontorType = kontorType,
    )

    private fun transportMedHistorikk(innslag: List<KontorhistorikkDto>?) = FakeHttpTransport().apply {
        leggIKøJson(GraphQlResponse(data = GraphQlData(kontorHistorikk = innslag)))
    }

    private fun historikkDto(
        kontorId: String = "0123",
        kontorNavn: String? = "NAV Oslo",
        kontorType: KontorTypeDto = KontorTypeDto.ARBEIDSOPPFOLGING,
        endretTidspunkt: String = "2024-05-01T10:15:30+02:00[Europe/Oslo]",
    ) = KontorhistorikkDto(
        kontorId = kontorId,
        kontorNavn = kontorNavn,
        kontorType = kontorType,
        endretTidspunkt = endretTidspunkt,
    )

    @Test
    fun `bygger default HttpKlient når transport ikke sendes inn`() {
        OppfølgingskontorHttpklient(
            baseUrl = baseUrl,
            authTokenProvider = authTokenProvider,
            clock = ObjectMother.clock,
        )
    }

    /**
     * Vi sammenligner mot hele objektet bevisst, slik at testen brekker dersom vi legger til (eller mister) felter på
     * [KontorTilhørighet] uten å tenke gjennom personvernkonsekvenser.
     */
    @Test
    fun `kontortilhørighet mapper kontortilhørigheten og POSTer kontorTilhorighet-spørringen til endepunktet`() {
        val transport = transportMed(dto(kontorId = "0123", kontorNavn = "NAV Oslo", kontorType = KontorTypeDto.ARENA))

        runTest {
            val resultat = client(transport).hentKontorTilhørighet(fnr).getOrNull().shouldNotBeNull()

            resultat.kontorTilhørighet shouldBe KontorTilhørighet(
                kontorId = "0123",
                kontorNavn = "NAV Oslo",
                kontorType = KontorType.ARENA,
            )
            resultat.httpKlientMetadata.statusCode shouldBe 200
        }

        val kall = transport.mottatteKall.single()
        kall.metode shouldBe "POST"
        kall.uri.toString() shouldBe "$baseUrl/graphql"
        kall.bodyTekst shouldContain "kontorTilhorighet(ident:"
        kall.bodyTekst shouldContain fnr.verdi
    }

    @Test
    fun `kontortilhørighet null kontorTilhorighet i responsen gir ingen kontortilhørighet`() {
        val transport = transportMed(null)

        runTest {
            client(transport).hentKontorTilhørighet(fnr).getOrNull().shouldNotBeNull().kontorTilhørighet shouldBe null
        }
    }

    @Test
    fun `kontortilhørighet null data uten errors gir ingen kontortilhørighet`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(GraphQlResponse(data = null))
        }

        runTest {
            client(transport).hentKontorTilhørighet(fnr).getOrNull().shouldNotBeNull().kontorTilhørighet shouldBe null
        }
    }

    @Test
    fun `non-200 fra tjenesten gir Left UventetHttpStatus`() {
        val transport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 503, body = """{"message": "noe gikk galt"}""")
        }

        runTest {
            val feil = client(transport).hentKontorTilhørighet(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.UventetHttpStatus>()
            feil.status shouldBe 503
            feil.httpKlientError.shouldBeInstanceOf<HttpKlientError.UventetStatus>().statusCode shouldBe 503
            feil.httpKlientMetadata.statusCode shouldBe 503
        }
    }

    @Test
    fun `nettverksfeil gir Left KallFeilet`() {
        val transport = FakeHttpTransport().apply { leggIKøException(java.io.IOException("simulert nettverksfeil")) }

        runTest {
            val feil = client(transport).hentKontorTilhørighet(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.KallFeilet>()
            feil.httpKlientError.shouldBeInstanceOf<HttpKlientError.NetworkError>()
            feil.httpKlientMetadata.statusCode shouldBe null
        }
    }

    /** En feil før requesten er sendt (her: token-henting som kaster) skal også ende som KallFeilet. */
    @Test
    fun `feilet token-henting gir Left KallFeilet uten at noe kall sendes`() {
        val transport = FakeHttpTransport()
        val klientMedFeilendeAuth = OppfølgingskontorHttpklient(
            baseUrl = baseUrl,
            authTokenProvider = object : AuthTokenProvider {
                override suspend fun hentToken(skipCache: Boolean): AccessToken = throw IllegalStateException("simulert token-feil")
            },
            clock = ObjectMother.clock,
            transport = transport,
        )

        runTest {
            val feil = klientMedFeilendeAuth.hentKontorTilhørighet(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.KallFeilet>()
            feil.httpKlientError.shouldBeInstanceOf<HttpKlientError.AuthError>()
        }

        transport.mottatteKall shouldBe emptyList()
    }

    @Test
    fun `GraphQL errors i respons gir Left GraphQlFeil`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                GraphQlResponse(
                    data = null,
                    errors = listOf(mapOf("message" to "noe gikk galt")),
                ),
            )
        }

        runTest {
            val feil = client(transport).hentKontorTilhørighet(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.GraphQlFeil>()
            feil.httpKlientMetadata.statusCode shouldBe 200
        }
    }

    @Test
    fun `tomt errors-felt behandles som suksess`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(
                GraphQlResponse(
                    data = GraphQlData(kontorTilhorighet = dto()),
                    errors = emptyList(),
                ),
            )
        }

        runTest {
            client(transport).hentKontorTilhørighet(fnr).getOrNull().shouldNotBeNull().kontorTilhørighet.shouldNotBeNull()
        }
    }

    @Test
    fun `kontortilhørighet ukjent kontorType gir Left KallFeilet med DeserializationError`() {
        val transport = FakeHttpTransport().apply {
            leggIKøStatus(
                statusCode = 200,
                body = """{"data": {"kontorTilhorighet": {"kontorId": "0123", "kontorNavn": "NAV Oslo", "kontorType": "EN_HELT_NY_TYPE"}}}""",
            )
        }

        runTest {
            val feil = client(transport).hentKontorTilhørighet(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.KallFeilet>()
            feil.httpKlientError.shouldBeInstanceOf<HttpKlientError.DeserializationError>()
            feil.httpKlientMetadata.statusCode shouldBe 200
        }
    }

    @Test
    fun `mapper alle kjente kontorType-verdier til domene-enum`() {
        KontorTypeDto.entries.map { it.toDomene() } shouldBe listOf(
            KontorType.ARBEIDSOPPFOLGING,
            KontorType.ARENA,
            KontorType.GEOGRAFISK_TILKNYTNING,
        )
    }

    /**
     * Vi sammenligner mot hele lista bevisst, slik at testen brekker dersom vi legger til (eller mister) felter på
     * [Kontorhistorikkinnslag] uten å tenke gjennom personvernkonsekvenser.
     */
    @Test
    fun `kontorhistorikk mapper alle innslag uten filtrering og POSTer kontorHistorikk-spørringen`() {
        val transport = transportMedHistorikk(
            listOf(
                historikkDto(
                    kontorId = "0123",
                    kontorNavn = "NAV Oslo",
                    kontorType = KontorTypeDto.ARBEIDSOPPFOLGING,
                    endretTidspunkt = "2024-05-01T10:15:30+02:00[Europe/Oslo]",
                ),
                historikkDto(
                    kontorId = "0456",
                    kontorNavn = null,
                    kontorType = KontorTypeDto.ARENA,
                    endretTidspunkt = "2024-03-01T08:00:00+01:00[Europe/Oslo]",
                ),
                historikkDto(
                    kontorId = "9999",
                    kontorNavn = "Skal IKKE filtreres ut",
                    kontorType = KontorTypeDto.GEOGRAFISK_TILKNYTNING,
                    endretTidspunkt = "2024-04-01T09:00:00+02:00[Europe/Oslo]",
                ),
            ),
        )

        runTest {
            val resultat = client(transport).hentKontorhistorikk(fnr).getOrNull().shouldNotBeNull()

            resultat.kontorhistorikk shouldBe Kontorhistorikk(
                listOf(
                    Kontorhistorikkinnslag(
                        kontorId = "0123",
                        kontorNavn = "NAV Oslo",
                        kontorType = KontorType.ARBEIDSOPPFOLGING,
                        endretTidspunkt = LocalDateTime.parse("2024-05-01T10:15:30"),
                    ),
                    Kontorhistorikkinnslag(
                        kontorId = "0456",
                        kontorNavn = null,
                        kontorType = KontorType.ARENA,
                        endretTidspunkt = LocalDateTime.parse("2024-03-01T08:00:00"),
                    ),
                    Kontorhistorikkinnslag(
                        kontorId = "9999",
                        kontorNavn = "Skal IKKE filtreres ut",
                        kontorType = KontorType.GEOGRAFISK_TILKNYTNING,
                        endretTidspunkt = LocalDateTime.parse("2024-04-01T09:00:00"),
                    ),
                ),
            )
            resultat.httpKlientMetadata.statusCode shouldBe 200
        }

        val kall = transport.mottatteKall.single()
        kall.metode shouldBe "POST"
        kall.uri.toString() shouldBe "$baseUrl/graphql"
        kall.bodyTekst shouldContain "kontorHistorikk(ident:"
        kall.bodyTekst shouldContain fnr.verdi
    }

    @Test
    fun `kontorhistorikk tom historikk gir tom liste`() {
        val transport = transportMedHistorikk(emptyList())

        runTest {
            client(transport).hentKontorhistorikk(fnr)
                .map { it.kontorhistorikk } shouldBe Kontorhistorikk(emptyList()).right()
        }
    }

    @Test
    fun `kontorhistorikk null kontorHistorikk i responsen gir tom liste`() {
        val transport = transportMedHistorikk(null)

        runTest {
            client(transport).hentKontorhistorikk(fnr)
                .map { it.kontorhistorikk } shouldBe Kontorhistorikk(emptyList()).right()
        }
    }

    @Test
    fun `kontorhistorikk null data uten errors gir tom liste`() {
        val transport = FakeHttpTransport().apply {
            leggIKøJson(GraphQlResponse(data = null))
        }

        runTest {
            client(transport).hentKontorhistorikk(fnr)
                .map { it.kontorhistorikk } shouldBe Kontorhistorikk(emptyList()).right()
        }
    }

    @Test
    fun `kontorhistorikk ukjent kontorType gir Left KallFeilet med DeserializationError`() {
        // Modellerer f.eks. en ukjent kontorType-verdi i responsen: den ekte pipelinen klarer ikke å tolke body-en til [GraphQlResponse], og gir DeserializationError.
        val transport = FakeHttpTransport().apply {
            leggIKøStatus(statusCode = 200, body = """{"data": {"kontorHistorikk": [{"kontorType": "EN_HELT_NY_TYPE"}]}}""")
        }

        runTest {
            val feil = client(transport).hentKontorhistorikk(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.KallFeilet>()
            feil.httpKlientError.shouldBeInstanceOf<HttpKlientError.DeserializationError>()
        }
    }

    @Test
    fun `kontorhistorikk konverterer endretTidspunkt fra UTC til Europe-Oslo wall-clock`() {
        // Sommertid: 08-00 UTC = 10-00 Oslo.
        // Vintertid: 08-00 UTC = 09-00 Oslo.
        val transport = transportMedHistorikk(
            listOf(
                historikkDto(kontorId = "sommer", endretTidspunkt = "2024-07-01T08:00:00Z[UTC]"),
                historikkDto(kontorId = "vinter", endretTidspunkt = "2024-01-15T08:00:00Z[UTC]"),
            ),
        )

        runTest {
            val innslag = client(transport).hentKontorhistorikk(fnr).getOrNull().shouldNotBeNull().kontorhistorikk.innslag
            innslag.single { it.kontorId == "sommer" }.endretTidspunkt shouldBe
                LocalDateTime.parse("2024-07-01T10:00:00")
            innslag.single { it.kontorId == "vinter" }.endretTidspunkt shouldBe
                LocalDateTime.parse("2024-01-15T09:00:00")
        }
    }

    /**
     * Verifiserer at vi takler ISO-8601-varianter et "vanlig" API kan finne på å returnere.
     * Alle inputene her representerer det samme øyeblikket (08:00 UTC = 10:00 Oslo i sommertid), så vi forventer samme vegg-klokke-tidspunkt i Oslo uansett serialiseringsstil.
     */
    @Test
    fun `kontorhistorikk parser ulike ISO-8601 sone-varianter til samme Oslo-wall-clock`() {
        val forventet = LocalDateTime.parse("2024-07-01T10:00:00")
        val varianter = listOf(
            // Java sin egen ZonedDateTime.toString() med Europe/Oslo
            "2024-07-01T10:00:00+02:00[Europe/Oslo]",
            // ZonedDateTime.toString() med UTC
            "2024-07-01T08:00:00Z[UTC]",
            // OffsetDateTime / ISO-instant med Z, uten zone-id
            "2024-07-01T08:00:00Z",
            // OffsetDateTime med eksplisitt +00:00 i stedet for Z
            "2024-07-01T08:00:00+00:00",
            // Offset uten zone-id (typisk fra mange JSON-APIer)
            "2024-07-01T10:00:00+02:00",
            // Med fraksjonelle sekunder (vi kapper dem siden domenet vårt er sekund-presisjon)
            "2024-07-01T08:00:00.000Z",
            // Et annet offset (New York sommertid) som peker på samme instant
            "2024-07-01T04:00:00-04:00",
        )

        varianter.forEach { input ->
            val transport = transportMedHistorikk(listOf(historikkDto(endretTidspunkt = input)))

            runTest {
                val faktisk = client(transport).hentKontorhistorikk(fnr).getOrNull().shouldNotBeNull()
                    .kontorhistorikk
                    .innslag
                    .single()
                    .endretTidspunkt
                withClue("input=$input") {
                    // Fraksjonelle sekunder blir bevart i LocalDateTime, men er 0 i alle våre eksempler.
                    faktisk shouldBe forventet
                }
            }
        }
    }

    @Test
    fun `kontorhistorikk ugyldig endretTidspunkt-format gir Left KallFeilet med DeserializationError`() {
        val transport = transportMedHistorikk(listOf(historikkDto(endretTidspunkt = "ikke-en-dato")))

        runTest {
            val feil = client(transport).hentKontorhistorikk(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.KallFeilet>()
            // Mappingfeil pakkes som DeserializationError slik at throwable og metadata følger med til logging.
            feil.httpKlientError.shouldBeInstanceOf<HttpKlientError.DeserializationError>()
            feil.httpKlientMetadata.statusCode shouldBe 200
        }
    }

    /**
     * Et tidsstempel uten sone/offset (ren `LocalDateTime`) er tvetydig – vi vet ikke hva avsender mente.
     * Vi velger eksplisitt å feile heller enn å gjette på Europe/Oslo, slik at vi ikke ender opp med stille feil dersom APIet endrer kontrakt.
     */
    @Test
    fun `kontorhistorikk tidsstempel uten sone gir Left KallFeilet`() {
        val transport = transportMedHistorikk(listOf(historikkDto(endretTidspunkt = "2024-07-01T10:00:00")))

        runTest {
            client(transport).hentKontorhistorikk(fnr).leftOrNull()
                .shouldNotBeNull()
                .shouldBeInstanceOf<KanIkkeHenteOppfølgingskontor.KallFeilet>()
        }
    }
}
