package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.route

import arrow.core.left
import arrow.core.right
import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.spyk
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.json.lesTre
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.AvvistMetadata
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangsvurderingAvvistÅrsak
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route.utbetaldataRoute
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service.UtbetaldataService
import no.nav.tiltakspenger.saksbehandling.felles.Loggkontekst
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgSøknad
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.medMaskinrute
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Aktør
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.KunneIkkeHenteUtbetalingsoversikt
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Oppslag
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Oppslagsperiodetype
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Utbetalingsoversiktgrunnlag
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.registrertUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utbetalingsoversikt.UtbetalingsoversiktFakeKlient
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.LocalDate

@Isolated("Fanger hendelser fra den felles auditloggeren.")
class UtbetaldataRouteTest {
    @Test
    fun `ferske oppslag viser endret kildesvar uten å endre lagret tilstand`() = medMaskinrute { kontekst ->
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
        val oversiktRepo = kontekst.utbetalingContext.utbetalingsoversiktRepo
        val statusFør = oversiktRepo.hentStatusForSak(sak.id)
        val sakFør = kontekst.sakContext.sakRepo.hentForSakId(sak.id)
        val dato = LocalDate.now(kontekst.clock)
        val utbetaldata = "/sak/${sak.saksnummer}/utbetaldata?fraOgMed=$dato&tilOgMed=$dato"
        client.get(utbetaldata) { bearerAuth(MASKINTOKEN) }.bodyAsText() shouldContain "\"utbetalinger\":[]"

        kontekst.utbetalingsoversiktFakeKlient.leggTilUtbetalinger(
            sak.fnr,
            listOf(registrertUtbetaling(utbetaltTil = Aktør.Person(sak.fnr), posteringsdato = dato, melding = "Rå melding")),
        )
        val betalingssvaret = client.get("$utbetaldata&testident=ubrukt&rolle=ubrukt") { bearerAuth(MASKINTOKEN) }
        betalingssvaret.status shouldBe HttpStatusCode.OK
        val betalingssvaretJson = lesTre(betalingssvaret.bodyAsText())
        val hentetTidspunkt = Instant.parse(betalingssvaretJson.get("hentetTidspunkt").asString())
        betalingssvaretJson.toString() shouldBe lesTre(
            """
            {
                "hentetTidspunkt":"$hentetTidspunkt",
                "oppslagsperiode":{"fraOgMed":"$dato","tilOgMed":"$dato"},
                "periodetype":"UTBETALINGSPERIODE",
                "filtrererPå":"posteringsdato",
                "utbetalinger":[{
                    "posteringsdato":"$dato",
                    "utbetalingsdato":"2025-08-15",
                    "utbetalingsstatus":"Utbetalt",
                    "nettobeløp":900.1,
                    "ytelser":[{"ytelsestype":"TILTAKSPENGER","ytelsesperiode":{"fraOgMed":"2025-08-01","tilOgMed":"2025-08-14"},"nettobeløp":900.1}]
                }]
            }
            """.trimIndent(),
        ).toString()
        kontekst.utbetalingsoversiktFakeKlient.sisteOppslagFor(sak.fnr) shouldBe
            Oppslag(Periode(dato, dato), Oppslagsperiodetype.UTBETALINGSPERIODE)

        kontekst.utbetalingsoversiktFakeKlient.leggTilFeil(
            sak.fnr,
            KunneIkkeHenteUtbetalingsoversikt.Tjenestefeil(ObjectMother.httpKlientUventetStatus(500)),
        )
        val kildefeil = client.get(utbetaldata) { bearerAuth(MASKINTOKEN) }
        kildefeil.status shouldBe HttpStatusCode.InternalServerError
        kildefeil.bodyAsText() shouldContain "feil_ved_kall_mot_utbetaldata"
        oversiktRepo.hentStatusForSak(sak.id) shouldBe statusFør
        kontekst.sakContext.sakRepo.hentForSakId(sak.id) shouldBe sakFør
    }

    @Test
    fun `tilgang og perioder valideres før kildeoppslag`() = medMaskinrute { kontekst ->
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
        kontekst.leggTilBruker("saksbehandler", ObjectMother.saksbehandler())
        val dato = LocalDate.now(kontekst.clock)
        val sti = "/sak/${sak.saksnummer}/utbetaldata"
        client.get(sti).status shouldBe HttpStatusCode.Unauthorized
        val kreverKlientId = "Applikasjonstokenet må ha en utfylt klient-ID som tekst i feltet azp. " +
            "Hent et nytt Azure-applikasjonstoken for saksbehandlings-API-et."
        listOf("maskin-uten-klient", "maskin-med-blank-klient").forEach { token ->
            val svar = client.get(sti) { bearerAuth(token) }
            svar.status shouldBe HttpStatusCode.Forbidden
            val feil = lesTre(svar.bodyAsText())
            feil.get("melding").asString() shouldBe kreverKlientId
            feil.get("kode").asString() shouldBe "ingen_tilgang"
        }
        listOf(sti, "$sti?fraOgMed=$dato&tilOgMed=$dato&testident=TEST-SAKSBEHANDLER&rolle=SAKSBEHANDLER").forEach { forespørsel ->
            val svar = client.get(forespørsel) { bearerAuth("maskin") }
            svar.status shouldBe HttpStatusCode.Forbidden
            val feil = lesTre(svar.bodyAsText())
            feil.get("melding").asString() shouldBe "Applikasjonstokenet mangler rollen hent_utbetaldata."
            feil.get("kode").asString() shouldBe "mangler_rolle"
        }
        listOf(
            "",
            "?fraOgMed=ugyldig&tilOgMed=$dato",
            "?fraOgMed=2025-02-30&tilOgMed=$dato",
            "?fraOgMed=$dato",
            "?fraOgMed=$dato&fraOgMed=$dato&tilOgMed=$dato",
            "?fraOgMed=$dato&tilOgMed=${dato.minusDays(1)}",
            "?fraOgMed=$dato&tilOgMed=${dato.plusDays(1)}",
        ).forEach { parametre ->
            client.get("$sti$parametre") { bearerAuth(MASKINTOKEN) }.status shouldBe HttpStatusCode.BadRequest
        }
        client.get("/sak/ugyldig/utbetaldata?fraOgMed=$dato&tilOgMed=$dato") { bearerAuth(MASKINTOKEN) }.status shouldBe HttpStatusCode.BadRequest
        val ukjent = Saksnummer.genererSaknummer(clock = kontekst.clock, løpenr = "9999")
        client.get("/sak/$ukjent/utbetaldata?fraOgMed=$dato&tilOgMed=$dato") { bearerAuth(MASKINTOKEN) }.status shouldBe HttpStatusCode.NotFound
        kontekst.utbetalingsoversiktFakeKlient.sisteOppslagFor(sak.fnr) shouldBe null
    }

    @Test
    fun `saksbehandlers oppslag krever personinnsyn og persontilgang før audit og kildekall`() {
        val person = mockk<PersonService>()
        coEvery { person.hentNåværendeOgHistoriskeFnr(any()) } answers { Fødselsnumre(firstArg()).right() }
        medMaskinrute(
            tilleggsruter = {
                utbetaldataRoute(
                    UtbetaldataService(
                        it.sakContext.sakService,
                        it.personContext.auditService,
                        person,
                        it.utbetalingContext.utbetalingsoversiktklient,
                        it.tilgangskontrollService,
                    ),
                    it.clock,
                )
            },
        ) { kontekst ->
            val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
            val saksbehandler = ObjectMother.saksbehandler()
            kontekst.leggTilBruker("saksbehandler", saksbehandler)
            kontekst.leggTilBruker("utvikler", ObjectMother.utvikler())
            kontekst.leggTilBruker("uten-rolle", ObjectMother.saksbehandlerUtenTilgang())
            val dato = LocalDate.now(kontekst.clock)
            val sti = "/sak/${sak.saksnummer}/utbetaldata?fraOgMed=$dato&tilOgMed=$dato"
            val auditlogger = LoggerFactory.getLogger("audit") as Logger
            val audit = ListAppender<ILoggingEvent>().apply { start() }
            auditlogger.addAppender(audit)
            try {
                val manglerPersoninnsyn = client.get(sti) { bearerAuth("utvikler") }
                manglerPersoninnsyn.status shouldBe HttpStatusCode.Forbidden
                manglerPersoninnsyn.bodyAsText() shouldContain "mangler_personinnsyn"
                client.get(sti) { bearerAuth("uten-rolle") }.status shouldBe HttpStatusCode.Forbidden
                val svar = client.get(sti) { bearerAuth("saksbehandler") }
                svar.status shouldBe HttpStatusCode.OK
                svar.bodyAsText() shouldContain "\"utbetalinger\":[]"
                kontekst.tilgangsmaskinFakeClient.leggTil(
                    sak.fnr,
                    Tilgangsvurdering.Avvist(
                        årsak = TilgangsvurderingAvvistÅrsak.SKJERMET,
                        begrunnelse = "Tilgang avvist",
                        metadata = AvvistMetadata(type = "test", avvisningskode = "test", navIdent = saksbehandler.navIdent, brukerIdent = sak.fnr),
                    ),
                )
                client.get(sti) { bearerAuth("saksbehandler") }.status shouldBe HttpStatusCode.Forbidden
                coVerify(exactly = 1) { person.hentNåværendeOgHistoriskeFnr(sak.fnr) }
                val melding = audit.list.map { it.formattedMessage }.single { "msg=Henter utbetaldata for saken" in it }
                melding shouldContain " suid=${saksbehandler.navIdent} "
                melding shouldContain " duid=${sak.fnr.verdi} "
            } finally {
                auditlogger.detachAppender(audit)
                audit.stop()
            }
        }
    }

    @Test
    fun `feil fra personoppslag gir feilsvar og auditeres før kildekall`() {
        val person = mockk<PersonService>()
        val audit = ListAppender<ILoggingEvent>()
        coEvery { person.hentNåværendeOgHistoriskeFnr(any()) } coAnswers {
            audit.list.map { it.formattedMessage }.count { " suid=maskin-id " in it } shouldBe 1
            KunneIkkeHenteFødselsnumre(
                loggkontekst = Loggkontekst("PDL svarte med HTTP 500"),
                sikkerloggkontekst = Loggkontekst("Rå respons fra PDL"),
            ).left()
        }
        medMaskinrute(
            tilleggsruter = {
                utbetaldataRoute(
                    UtbetaldataService(
                        it.sakContext.sakService,
                        it.personContext.auditService,
                        person,
                        it.utbetalingContext.utbetalingsoversiktklient,
                        it.tilgangskontrollService,
                    ),
                    it.clock,
                )
            },
        ) { kontekst ->
            val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
            val dato = LocalDate.now(kontekst.clock)
            val auditlogger = LoggerFactory.getLogger("audit") as Logger
            val servicelogger = LoggerFactory.getLogger(UtbetaldataService::class.java) as Logger
            val servicelogg = ListAppender<ILoggingEvent>().apply { start() }
            audit.start()
            auditlogger.addAppender(audit)
            servicelogger.addAppender(servicelogg)
            try {
                val svar = client.get("/sak/${sak.saksnummer}/utbetaldata?fraOgMed=$dato&tilOgMed=$dato") { bearerAuth(MASKINTOKEN) }
                svar.status shouldBe HttpStatusCode.InternalServerError
                svar.bodyAsText() shouldContain "feil_ved_kall_mot_pdl"
                audit.list.map { it.formattedMessage }.single { " suid=maskin-id " in it } shouldContain " duid=${sak.fnr.verdi} "
                val feillogg = servicelogg.list.single { it.level == Level.ERROR }.formattedMessage
                feillogg shouldContain "PDL svarte med HTTP 500"
                feillogg shouldNotContain "Rå respons fra PDL"
                feillogg shouldNotContain sak.fnr.verdi
            } finally {
                servicelogger.detachAppender(servicelogg)
                servicelogg.stop()
                auditlogger.detachAppender(audit)
                audit.stop()
            }
            kontekst.utbetalingsoversiktFakeKlient.sisteOppslagFor(sak.fnr) shouldBe null
        }
    }

    @Test
    fun `vellykket oppslag logger bare operasjon og klient-ID`() = medMaskinrute { kontekst ->
        val (sak) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedMåned("32"))
        val dato = LocalDate.now(kontekst.clock)
        val logger = LoggerFactory.getLogger("no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route.UtbetaldataRoute") as Logger
        val logg = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(logg)
        try {
            client.get("/sak/${sak.saksnummer}/utbetaldata?fraOgMed=$dato&tilOgMed=$dato") { bearerAuth(MASKINTOKEN) }.status shouldBe HttpStatusCode.OK
            logg.list.filter { it.level == Level.INFO }.map { it.formattedMessage } shouldBe
                listOf("Vellykket maskinoppslag: operasjon=utbetaldata, klientId=maskin-id")
        } finally {
            logger.detachAppender(logg)
            logg.stop()
        }
    }

    @Test
    fun `alle identene må være syntetiske før kildekall for både maskin og saksbehandler`() {
        val ekteFnr = fnrMedMåned("31")
        val fnrMedEkteHistorisk = fnrMedMåned("32")
        val syntetiskFnr = fnrMedMåned("99")
        val identerPerSak = mapOf(
            fnrMedEkteHistorisk to Fødselsnumre(fnrMedEkteHistorisk, listOf(fnrMedMåned("99"), fnrMedMåned("31"))),
            syntetiskFnr to Fødselsnumre(syntetiskFnr, listOf(fnrMedMåned("32"))),
        )
        val alleIdenter = listOf(ekteFnr) + identerPerSak.values.flatMap { it.alle }
        val person = mockk<PersonService>()
        coEvery { person.hentNåværendeOgHistoriskeFnr(any()) } answers { (identerPerSak[firstArg()] ?: Fødselsnumre(firstArg())).right() }
        val klient = spyk(UtbetalingsoversiktFakeKlient())
        medMaskinrute(
            tilleggsruter = {
                utbetaldataRoute(
                    UtbetaldataService(
                        it.sakContext.sakService,
                        it.personContext.auditService,
                        person,
                        klient,
                        it.tilgangskontrollService,
                    ),
                    it.clock,
                )
            },
        ) { kontekst ->
            kontekst.leggTilBruker("saksbehandler", ObjectMother.saksbehandler())
            val (ekteSak) = opprettSakOgSøknad(tac = kontekst, fnr = ekteFnr)
            val (sakMedEkteHistorisk) = opprettSakOgSøknad(tac = kontekst, fnr = fnrMedEkteHistorisk)
            val (syntetiskSak) = opprettSakOgSøknad(tac = kontekst, fnr = syntetiskFnr)
            val dato = LocalDate.now(kontekst.clock)
            val logger = LoggerFactory.getLogger("no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route.UtbetaldataRoute") as Logger
            val logg = ListAppender<ILoggingEvent>().apply { start() }
            logger.addAppender(logg)
            try {
                listOf(MASKINTOKEN, "saksbehandler").forEach { token ->
                    listOf(ekteSak, sakMedEkteHistorisk).forEach { sak ->
                        val svar = client.get("/sak/${sak.saksnummer}/utbetaldata?fraOgMed=$dato&tilOgMed=$dato") { bearerAuth(token) }
                        svar.status shouldBe HttpStatusCode.Forbidden
                        val tekst = svar.bodyAsText()
                        lesTre(tekst).get("kode").asString() shouldBe "ikke_syntetisk_ident"
                        alleIdenter.forEach { tekst shouldNotContain it.verdi }
                    }
                }
                coVerify(exactly = 0) { klient.hent(any(), any(), any(), any()) }
                coVerify(exactly = 0) { person.hentNåværendeOgHistoriskeFnr(ekteFnr) }
                logg.list.filter { it.level == Level.WARN }.size shouldBe 4
                logg.list.map { it.formattedMessage }.forEach { melding ->
                    alleIdenter.forEach { melding shouldNotContain it.verdi }
                }
            } finally {
                logger.detachAppender(logg)
                logg.stop()
            }
            listOf(MASKINTOKEN, "saksbehandler").forEach { token ->
                client.get("/sak/${syntetiskSak.saksnummer}/utbetaldata?fraOgMed=$dato&tilOgMed=$dato") { bearerAuth(token) }.status shouldBe HttpStatusCode.OK
            }
            val lagretSak = kontekst.sakContext.sakRepo.hentForSakId(syntetiskSak.id).shouldNotBeNull()
            val grunnlag = Utbetalingsoversiktgrunnlag.forSak(lagretSak, identerPerSak.getValue(syntetiskFnr))
            coVerify(exactly = 2) { klient.hent(grunnlag, Periode(dato, dato), Oppslagsperiodetype.UTBETALINGSPERIODE, any()) }
            coVerify(exactly = 2) { klient.hent(any(), any(), any(), any()) }
        }
    }

    @Test
    fun `sak uten behandlingsgrunnlag gir tomt svar uten kildekall etter persontilgang og sperre`() = medMaskinrute { kontekst ->
        val saksbehandler = ObjectMother.saksbehandler()
        kontekst.leggTilBruker("saksbehandler", saksbehandler)
        val (sak) = kontekst.sakContext.sakService.hentEllerOpprettSak(fnrMedMåned("32"), CorrelationId.generate())
        val (ekteSak) = kontekst.sakContext.sakService.hentEllerOpprettSak(fnrMedMåned("31"), CorrelationId.generate())
        val dato = LocalDate.now(kontekst.clock)
        listOf(sak, ekteSak).forEach { kontekst.tilgangsmaskinFakeClient.leggTil(it.fnr, Tilgangsvurdering.Godkjent) }
        val stiFor = { saksnummer: Saksnummer -> "/sak/$saksnummer/utbetaldata?fraOgMed=$dato&tilOgMed=$dato" }
        listOf(MASKINTOKEN, "saksbehandler").forEach { token ->
            val avvist = client.get(stiFor(ekteSak.saksnummer)) { bearerAuth(token) }
            avvist.status shouldBe HttpStatusCode.Forbidden
            avvist.bodyAsText() shouldContain "ikke_syntetisk_ident"
            val svar = client.get(stiFor(sak.saksnummer)) { bearerAuth(token) }
            svar.status shouldBe HttpStatusCode.OK
            svar.bodyAsText() shouldContain "\"utbetalinger\":[]"
        }
        listOf(sak, ekteSak).forEach { sakUtenTilgang ->
            kontekst.tilgangsmaskinFakeClient.leggTil(
                sakUtenTilgang.fnr,
                Tilgangsvurdering.Avvist(
                    årsak = TilgangsvurderingAvvistÅrsak.SKJERMET,
                    begrunnelse = "Tilgang avvist",
                    metadata = AvvistMetadata(type = "test", avvisningskode = "test", navIdent = saksbehandler.navIdent, brukerIdent = sakUtenTilgang.fnr),
                ),
            )
            val svar = client.get(stiFor(sakUtenTilgang.saksnummer)) { bearerAuth("saksbehandler") }
            svar.status shouldBe HttpStatusCode.Forbidden
            svar.bodyAsText() shouldNotContain "ikke_syntetisk_ident"
        }
        kontekst.utbetalingsoversiktFakeKlient.sisteOppslagFor(sak.fnr) shouldBe null
        kontekst.utbetalingsoversiktFakeKlient.sisteOppslagFor(ekteSak.fnr) shouldBe null
    }

    @Test
    fun `produksjonsoppsettet har ikke utbetaldataruten`() {
        withTestApplicationContext {
            client.get("/sak/202501011001/utbetaldata").status shouldBe HttpStatusCode.NotFound
        }
    }
}

private const val MASKINTOKEN = "maskin-med-utbetaldata"

/** Lager en ident fra en generert ident med [måned] i sifrene for måned. */
private fun fnrMedMåned(måned: String): Fnr = Fnr.fromString(Fnr.random().verdi.replaceRange(2, 4, måned))
