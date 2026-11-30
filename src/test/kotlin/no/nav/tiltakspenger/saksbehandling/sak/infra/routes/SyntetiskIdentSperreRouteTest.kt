package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.AvvistMetadata
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangsvurderingAvvistÅrsak
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedInMemoryDb
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.dev.person.SyntetiskIdentSperre
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.oppdragstilstand.hentOppdragstilstandRoute
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.saksoppslag.utviklingstilgangForSaksoppslag
import no.nav.tiltakspenger.saksbehandling.felles.Loggkontekst
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgSøknad
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.json.JSONObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.slf4j.LoggerFactory

/**
 * Sperren for syntetiske identer på leserutene i utviklingsimaget, se [SyntetiskIdentSperre].
 * Oppslagene går gjennom `GET /sak/{saksnummer}` og oppdragstilstandsruten med maskin og saksbehandler, og gjennom `POST /sak` med saksbehandler på fnr, sak-id og saksnummer.
 */
@Isolated("Fanger hendelser fra den felles loggeren for maskinoppslag.")
class SyntetiskIdentSperreRouteTest {
    @Test
    fun `saksident med måned 31 avvises før PDL på alle oppslagene`() = medSperre { kontekst, person, _ ->
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("31"))
        alleOppslag(sak).forEach { it.skalVæreAvvist(sak, HttpStatusCode.Forbidden, "ikke_syntetisk_ident") }
        coVerify(exactly = 0) { person.hentNåværendeOgHistoriskeFnr(any()) }
    }

    @Test
    fun `saksident og historikk med måned 32 eller høyere gir svar med ett PDL-kall per oppslag`() = medSperre { kontekst, person, identer ->
        val fnr = fnrMedMåned("32")
        identer[fnr] = Fødselsnumre(fnr, listOf(fnrMedMåned("32"), fnrMedMåned("99"))).right()
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnr)
        val svarene = alleOppslag(sak)
        svarene.forEach {
            it.status shouldBe HttpStatusCode.OK
            it.bodyAsText() shouldContain sak.saksnummer.verdi
        }
        coVerify(exactly = svarene.size) { person.hentNåværendeOgHistoriskeFnr(any()) }
        coVerify(exactly = svarene.size) { person.hentNåværendeOgHistoriskeFnr(fnr) }
    }

    @Test
    fun `historisk ident med måned 31 avviser hele oppslaget uten å røpe identene`() = medSperre { kontekst, person, identer ->
        val fnr = fnrMedMåned("32")
        val historisk = fnrMedMåned("31")
        identer[fnr] = Fødselsnumre(fnr, listOf(fnrMedMåned("99"), historisk)).right()
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnr)
        val svarene = alleOppslag(sak)
        svarene.forEach { it.skalVæreAvvist(sak, HttpStatusCode.Forbidden, "ikke_syntetisk_ident", historisk) }
        coVerify(exactly = svarene.size) { person.hentNåværendeOgHistoriskeFnr(fnr) }
    }

    @Test
    fun `feil fra PDL stanser oppslaget`() = medSperre { kontekst, _, identer ->
        val fnr = fnrMedMåned("32")
        identer[fnr] = KunneIkkeHenteFødselsnumre(Loggkontekst("Kunne ikke hente identer fra PDL"), Loggkontekst("PDL svarte med feil")).left()
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnr)
        alleOppslag(sak).forEach { it.skalVæreAvvist(sak, HttpStatusCode.InternalServerError, "feil_ved_kall_mot_pdl") }
    }

    @Test
    fun `svarene før saken er funnet er uendret og kaller ikke PDL`() = medSperre { kontekst, person, _ ->
        kontekst.leggTilBruker("uten-rolle", ObjectMother.saksbehandlerUtenTilgang())
        kontekst.leggTilBruker("utvikler", ObjectMother.utvikler())
        val ekteFnr = fnrMedMåned("31").verdi
        client.get("/sak/ugyldig").status shouldBe HttpStatusCode.Unauthorized
        client.get("/sak/ugyldig") { bearerAuth("uten-rolle") }.status shouldBe HttpStatusCode.Forbidden
        client.get("/sak/ugyldig") { bearerAuth(SAKSBEHANDLER) }.status shouldBe HttpStatusCode.BadRequest
        client.post("/sak").status shouldBe HttpStatusCode.Unauthorized
        søk(ekteFnr, token = MASKIN).status shouldBe HttpStatusCode.Forbidden
        søk(ekteFnr, token = "uten-rolle").status shouldBe HttpStatusCode.Forbidden
        søk(ekteFnr, token = "utvikler").status shouldBe HttpStatusCode.BadRequest
        søk(fnrMedMåned("32").verdi).status shouldBe HttpStatusCode.NotFound
        coVerify(exactly = 0) { person.hentNåværendeOgHistoriskeFnr(any()) }
    }

    @Test
    fun `søk på ikke-syntetisk fnr gir identisk 403 både med og uten sak og ved sperret persontilgang`() = medSperre { kontekst, person, _ ->
        val (eksisterendeSak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("31"))
        avvisPersontilgang(kontekst, eksisterendeSak.fnr)
        val manglendeEkte = fnrMedMåned("31")
        val svarEksisterende = søk(eksisterendeSak.fnr.verdi)
        val svarManglende = søk(manglendeEkte.verdi)
        svarEksisterende.skalVæreAvvist(eksisterendeSak, HttpStatusCode.Forbidden, "ikke_syntetisk_ident")
        svarManglende.status shouldBe HttpStatusCode.Forbidden
        svarManglende.bodyAsText() shouldBe svarEksisterende.bodyAsText()
        svarManglende.bodyAsText() shouldNotContain manglendeEkte.verdi
        søk(fnrMedMåned("32").verdi).status shouldBe HttpStatusCode.NotFound
        coVerify(exactly = 0) { person.hentNåværendeOgHistoriskeFnr(any()) }
    }

    @Test
    fun `nektet persontilgang stanser før PDL ved søk med saksnummer og for oppdragstilstand`() = medSperre { kontekst, person, _ ->
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
        avvisPersontilgang(kontekst, sak.fnr)
        listOf(
            søk(sak.saksnummer.verdi),
            client.get("/sak/${sak.saksnummer.verdi}") { bearerAuth(SAKSBEHANDLER) },
            client.get("/sak/${sak.saksnummer.verdi}/oppdragstilstand") { bearerAuth(SAKSBEHANDLER) },
        ).forEach {
            it.status shouldBe HttpStatusCode.Forbidden
            it.bodyAsText() shouldNotContain "ikke_syntetisk_ident"
            it.bodyAsText() shouldNotContain sak.fnr.verdi
        }
        coVerify(exactly = 0) { person.hentNåværendeOgHistoriskeFnr(any()) }
    }

    @Test
    fun `utvikler får sladdet sak ved søk med saksnummer`() = medSperre { kontekst, person, _ ->
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
        kontekst.leggTilBruker("utvikler", ObjectMother.utvikler())
        val respons = søk(sak.saksnummer.verdi, token = "utvikler")
        respons.status shouldBe HttpStatusCode.OK
        val fnr = JSONObject(respons.bodyAsText()).getJSONObject("fnr")
        fnr.getBoolean("erSladdet") shouldBe true
        fnr.getString("verdi") shouldNotContain sak.fnr.verdi
        coVerify(exactly = 1) { person.hentNåværendeOgHistoriskeFnr(sak.fnr) }
    }

    @Test
    fun `sperrede maskinoppslag auditeres men gir ikke suksesslogg`() {
        val audit = mockk<AuditService>(relaxed = true)
        val logger = LoggerFactory.getLogger(MASKINOPPSLAG_LOGGER) as Logger
        val applogg = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(applogg)
        try {
            medSperre(audit = audit) { kontekst, _, _ ->
                val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("31"))
                client.get("/sak/${sak.saksnummer.verdi}") { bearerAuth(MASKIN) }
                    .skalVæreAvvist(sak, HttpStatusCode.Forbidden, "ikke_syntetisk_ident")
                client.get("/sak/${sak.saksnummer.verdi}/oppdragstilstand") { bearerAuth(MASKIN) }
                    .skalVæreAvvist(sak, HttpStatusCode.Forbidden, "ikke_syntetisk_ident")
                coVerify(exactly = 1) {
                    audit.logMedBrukerId(
                        brukerId = sak.fnr,
                        navIdent = "maskin-id",
                        action = AuditLogEvent.Action.ACCESS,
                        contextMessage = any(),
                        correlationId = any(),
                    )
                }
                coVerify(exactly = 1) {
                    audit.logMedSaksnummer(
                        saksnummer = sak.saksnummer,
                        navIdent = "maskin-id",
                        action = AuditLogEvent.Action.ACCESS,
                        contextMessage = any(),
                        correlationId = any(),
                    )
                }
                applogg.list.size shouldBe 0
            }
        } finally {
            logger.detachAppender(applogg)
            applogg.stop()
        }
    }

    @Test
    fun `utviklingsimaget kobler sperren inn på alle leserutene`() = medMaskinrute { kontekst ->
        kontekst.leggTilBruker(SAKSBEHANDLER, ObjectMother.saksbehandler())
        val (ekteSak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("31"))
        val (syntetiskSak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
        alleOppslag(ekteSak).forEach { it.skalVæreAvvist(ekteSak, HttpStatusCode.Forbidden, "ikke_syntetisk_ident") }
        alleOppslag(syntetiskSak).forEach { it.status shouldBe HttpStatusCode.OK }
    }

    @Test
    fun `produksjonsoppsettet slipper gjennom ekte ident på saksoppslagene`() = withTestApplicationContext { kontekst ->
        kontekst.leggTilBruker(SAKSBEHANDLER, ObjectMother.saksbehandler())
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("31"))
        client.get("/sak/${sak.saksnummer.verdi}") { bearerAuth(SAKSBEHANDLER) }.status shouldBe HttpStatusCode.OK
        listOf(sak.fnr.verdi, sak.id.toString(), sak.saksnummer.verdi).forEach { søk(it).status shouldBe HttpStatusCode.OK }
    }
}

private const val MASKIN = "maskin"
private const val SAKSBEHANDLER = "saksbehandler"

private typealias Identoppslag = MutableMap<Fnr, Either<KunneIkkeHenteFødselsnumre, Fødselsnumre>>

/**
 * Starter utviklingsoppsettet med en sperre som henter identene fra [Identoppslag].
 * En ident uten oppføring har ingen historikk.
 */
private fun medSperre(
    audit: AuditService? = null,
    test: suspend ApplicationTestBuilder.(TestApplicationContextMedInMemoryDb, PersonService, Identoppslag) -> Unit,
) {
    val identer: Identoppslag = mutableMapOf()
    val person = mockk<PersonService>()
    coEvery { person.hentNåværendeOgHistoriskeFnr(any()) } answers { identer[firstArg()] ?: Fødselsnumre(firstArg()).right() }
    medMaskinrute(
        opprettSaksoppslagstilgang = { tilgangskontrollService, auditService, clock, _ ->
            utviklingstilgangForSaksoppslag(tilgangskontrollService, audit ?: auditService, clock, person)
        },
        tilleggsruter = { kontekst ->
            hentOppdragstilstandRoute(
                sakService = kontekst.sakContext.sakService,
                utbetalingRepo = kontekst.utbetalingContext.utbetalingRepo,
                auditService = audit ?: kontekst.personContext.auditService,
                tilgangskontrollService = kontekst.tilgangskontrollService,
                syntetiskIdentSperre = SyntetiskIdentSperre(person),
                tillatMaskintoken = true,
            )
        },
    ) { kontekst ->
        kontekst.leggTilBruker(SAKSBEHANDLER, ObjectMother.saksbehandler())
        this.test(kontekst, person, identer)
    }
}

/** Gjør alle leseoppslagene på saken som sperren gjelder, med begge tokenvariantene der ruten tillater dem. */
private suspend fun ApplicationTestBuilder.alleOppslag(sak: Sak): List<HttpResponse> = listOf(
    client.get("/sak/${sak.saksnummer.verdi}") { bearerAuth(MASKIN) },
    client.get("/sak/${sak.saksnummer.verdi}") { bearerAuth(SAKSBEHANDLER) },
    søk(sak.fnr.verdi),
    søk(sak.id.toString()),
    søk(sak.saksnummer.verdi),
    client.get("/sak/${sak.saksnummer.verdi}/oppdragstilstand") { bearerAuth(MASKIN) },
    client.get("/sak/${sak.saksnummer.verdi}/oppdragstilstand") { bearerAuth(SAKSBEHANDLER) },
)

private suspend fun ApplicationTestBuilder.søk(id: String, token: String = SAKSBEHANDLER): HttpResponse = client.post("/sak") {
    bearerAuth(token)
    contentType(ContentType.Application.Json)
    setBody("""{"fnr":"$id"}""")
}

private fun avvisPersontilgang(kontekst: TestApplicationContextMedInMemoryDb, fnr: Fnr) {
    kontekst.tilgangsmaskinFakeClient.leggTil(
        fnr,
        Tilgangsvurdering.Avvist(
            årsak = TilgangsvurderingAvvistÅrsak.SKJERMET,
            begrunnelse = "Tilgang er avvist",
            metadata = AvvistMetadata(type = "test", avvisningskode = "test", navIdent = ObjectMother.saksbehandler().navIdent, brukerIdent = fnr),
        ),
    )
}

private suspend fun HttpResponse.skalVæreAvvist(sak: Sak, forventetStatus: HttpStatusCode, kode: String, vararg andreIdenter: Fnr) {
    status shouldBe forventetStatus
    val tekst = bodyAsText()
    tekst shouldContain kode
    (listOf(sak.fnr) + andreIdenter).forEach { tekst shouldNotContain it.verdi }
    tekst shouldNotContain sak.saksnummer.verdi
    tekst shouldNotContain sak.id.toString()
}
