package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.Route
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksbehandlerrolle
import no.nav.tiltakspenger.libs.common.Saksbehandlerroller
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.texas.IdentityProvider
import no.nav.tiltakspenger.libs.texas.client.TexasIntrospectionResponse
import no.nav.tiltakspenger.saksbehandling.auth.infra.TexasClientFake
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.AvvistMetadata
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangsvurderingAvvistÅrsak
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.SøknadsbehandlingsresultatType
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedInMemoryDb
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.dev.Utviklingsruter
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.STANDARD_TESTIDENT
import no.nav.tiltakspenger.saksbehandling.fixedClock
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.søknadsbehandlingUnderBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.saksbehandler.EntraGruppe
import no.nav.tiltakspenger.saksbehandling.saksbehandler.KanIkkeHenteGrupper
import org.json.JSONObject
import org.junit.jupiter.api.Test
import org.skyscreamer.jsonassert.JSONAssert
import org.skyscreamer.jsonassert.JSONCompareMode
import org.slf4j.LoggerFactory
import java.util.UUID

class MaskinSakRouteTest {
    @Test
    fun `kall uten token gir 401`() = medMaskinrute {
        client.get("/sak/ugyldig").status shouldBe HttpStatusCode.Unauthorized
    }

    @Test
    fun `maskin uten klient-ID eller med blank klient-ID får 403 før validering`() = medMaskinrute {
        listOf("maskin-uten-klient", "maskin-med-blank-klient").forEach { token ->
            val respons = client.get("/sak/ugyldig?testident=") { bearerAuth(token) }
            respons.status shouldBe HttpStatusCode.Forbidden
            JSONObject(respons.bodyAsText()).getString("kode") shouldBe "ingen_tilgang"
        }
    }

    @Test
    fun `ugyldig saksnummer gir 400`() = medMaskinrute {
        client.get("/sak/ugyldig") { bearerAuth("maskin") }.status shouldBe HttpStatusCode.BadRequest
    }

    @Test
    fun `ukjent saksnummer gir 404`() = medMaskinrute { kontekst ->
        val saksnummer = Saksnummer.genererSaknummer(clock = kontekst.clock, løpenr = "9999")
        val respons = client.get("/sak/${saksnummer.verdi}") { bearerAuth("maskin") }
        respons.status shouldBe HttpStatusCode.NotFound
        respons.bodyAsText() shouldBe "Fant ikke sak med saksnummer $saksnummer"
    }

    @Test
    fun `maskin får usladdet sak med kommandoer for testaktøren og rollene fra Entra`() = medMaskinrute { kontekst ->
        val (sak, _, behandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        val standard = ObjectMother.saksbehandler(
            navIdent = "Z994127",
            roller = Saksbehandlerroller(listOf(Saksbehandlerrolle.SAKSBEHANDLER, Saksbehandlerrolle.BESLUTTER)),
        )
        val saksbehandler = ObjectMother.saksbehandler(navIdent = "Z994144")
        val beslutter = ObjectMother.beslutter(navIdent = "Z994363")
        checkNotNull(taRammebehandlinger(kontekst, listOf(sak.id to behandling.id), standard))

        fun kommandoer(svar: JSONObject) =
            svar.getJSONArray("rammebehandlinger").getJSONObject(0).getJSONArray("gyldigeKommandoer").toString()

        suspend fun sammenlignMedSaksbehandler(query: String, saksbehandler: Saksbehandler): JSONObject {
            val forventet = checkNotNull(hentSakForSaksnummer(kontekst, sak.saksnummer, saksbehandler))
            val respons = client.get("/sak/${sak.saksnummer.verdi}$query") { bearerAuth("maskin") }
            respons.status shouldBe HttpStatusCode.OK
            return JSONObject(respons.bodyAsText()).also { JSONAssert.assertEquals(forventet, it, JSONCompareMode.STRICT) }
        }

        val logger = LoggerFactory.getLogger(MASKINOPPSLAG_LOGGER) as Logger
        val applogg = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(applogg)
        try {
            val standardsvar = sammenlignMedSaksbehandler("", standard)
            standardsvar.getJSONObject("fnr").getString("verdi") shouldBe sak.fnr.verdi
            standardsvar.getJSONObject("fnr").getBoolean("erSladdet") shouldBe false
            kommandoer(standardsvar) shouldContain "\"Saksbehandle\""
            kommandoer(sammenlignMedSaksbehandler("?testident=Z994144", saksbehandler)) shouldContain "\"OvertaSaksbehandler\""
            kommandoer(sammenlignMedSaksbehandler("?testident=Z994363", beslutter)) shouldNotContain "\"OvertaSaksbehandler\""

            applogg.list.size shouldBe 3
            applogg.list.forEach {
                it.level shouldBe Level.INFO
                it.formattedMessage shouldContain "Vellykket maskinoppslag: operasjon=saksoppslag, klientId=maskin-id"
                it.formattedMessage shouldNotContain sak.fnr.verdi
                it.formattedMessage shouldNotContain sak.saksnummer.verdi
            }
            val (standardlogg, saksbehandlerlogg, beslutterlogg) = applogg.list.map { it.formattedMessage }
            standardlogg shouldContain "testident=Z994127, roller=[SAKSBEHANDLER, BESLUTTER]"
            saksbehandlerlogg shouldContain "testident=Z994144, roller=[SAKSBEHANDLER]"
            beslutterlogg shouldContain "testident=Z994363, roller=[BESLUTTER]"
        } finally {
            logger.detachAppender(applogg)
            applogg.stop()
        }
    }

    @Test
    fun `testident som ikke er en Nav-ident gir 400, også tp-sak`() = medMaskinrute { kontekst ->
        val saksnummer = Saksnummer.genererSaknummer(clock = kontekst.clock, løpenr = "9999")
        listOf(
            "testident=ugyldig-verdi",
            "testident=",
            "testident=Z994144&testident=Z994363",
            "testident=$AUTOMATISK_SAKSBEHANDLER_ID",
            "testident=z123456",
        ).forEach { query ->
            val respons = client.get("/sak/${saksnummer.verdi}?$query") { bearerAuth("maskin") }
            respons.status shouldBe HttpStatusCode.BadRequest
            val svar = respons.bodyAsText()
            JSONObject(svar).getString("kode") shouldBe "ugyldig_testident"
            svar shouldNotContain "ugyldig-verdi"
        }
    }

    @Test
    fun `testident uten noen av appens roller i Entra gir 403`() = medMaskinrute { kontekst ->
        val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        listOf("Z994380", "Z123456").forEach { testident ->
            val respons = client.get("/sak/${sak.saksnummer.verdi}?testident=$testident") { bearerAuth("maskin") }
            respons.status shouldBe HttpStatusCode.Forbidden
            respons.bodyAsText() shouldNotContain sak.fnr.verdi
        }
    }

    @Test
    fun `feil fra entra-proxy gir 500`() = medMaskinrute { kontekst ->
        val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        kontekst.entraProxyFakeClient.feilFor(STANDARD_TESTIDENT, KanIkkeHenteGrupper.KallFeilet(ObjectMother.httpKlientUventetStatus()))
        val respons = client.get("/sak/${sak.saksnummer.verdi}") { bearerAuth("maskin") }
        respons.status shouldBe HttpStatusCode.InternalServerError
        JSONObject(respons.bodyAsText()).getString("kode") shouldBe "kunne_ikke_hente_roller"
    }

    @Test
    fun `leserolle får sladdet sak selv med testparametere`() = medMaskinrute { kontekst ->
        val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        kontekst.leggTilBruker("utvikler", ObjectMother.utvikler())
        val respons = client.get("/sak/${sak.saksnummer.verdi}?testident=Z994144") {
            bearerAuth("utvikler")
        }
        respons.status shouldBe HttpStatusCode.OK
        val fnr = JSONObject(respons.bodyAsText()).getJSONObject("fnr")
        fnr.getBoolean("erSladdet") shouldBe true
        fnr.getString("verdi") shouldNotContain sak.fnr.verdi
    }

    @Test
    fun `gammel maskinsti gir 404 også i dev`() = medMaskinrute { kontekst ->
        val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst)
        client.get("/maskin/sak/${sak.saksnummer.verdi}") { bearerAuth("maskin") }.status shouldBe HttpStatusCode.NotFound
    }

    @Test
    fun `testparametere overstyrer ikke saksbehandlers persontilgang`() = medMaskinrute { kontekst ->
        val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        val saksbehandler = ObjectMother.saksbehandler()
        kontekst.leggTilBruker("saksbehandler", saksbehandler)
        kontekst.tilgangsmaskinFakeClient.leggTil(
            sak.fnr,
            Tilgangsvurdering.Avvist(
                årsak = TilgangsvurderingAvvistÅrsak.SKJERMET,
                begrunnelse = "Tilgang er avvist",
                metadata = AvvistMetadata(type = "test", avvisningskode = "test", navIdent = saksbehandler.navIdent, brukerIdent = sak.fnr),
            ),
        )
        val respons = client.get("/sak/${sak.saksnummer.verdi}?testident=Z994363") {
            bearerAuth("saksbehandler")
        }
        respons.status shouldBe HttpStatusCode.Forbidden
        respons.bodyAsText() shouldNotContain sak.fnr.verdi
    }

    @Test
    fun `maskin uten testident oppdaterer simulering som den tildelte saksbehandleren og auditeres med klient-ID`() = medMaskinrute { kontekst ->
        val (sak, _, behandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        checkNotNull(taRammebehandlinger(kontekst, listOf(sak.id to behandling.id), ObjectMother.saksbehandler(navIdent = "Z994127")))
        val auditlogger = LoggerFactory.getLogger("audit") as Logger
        val auditlogg = ListAppender<ILoggingEvent>().apply { start() }
        auditlogger.addAppender(auditlogg)
        try {
            val respons = client.post("/sak/${sak.id}/behandling/${behandling.id}/oppdaterSimulering") {
                bearerAuth("maskin")
            }
            respons.status shouldBe HttpStatusCode.OK
            auditlogg.list.map { it.formattedMessage }.single { "msg=Saksbehandler har oppdatert simuleringen" in it } shouldContain " suid=maskin-id "
        } finally {
            auditlogger.detachAppender(auditlogg)
            auditlogg.stop()
        }
    }

    @Test
    fun `tildelt ident er beslutteren når behandlingen er under beslutning`() = medMaskinrute { kontekst ->
        val sak = kontekst.søknadsbehandlingUnderBeslutning(
            fnr = fnrMedMåned("32"),
            beslutter = ObjectMother.beslutter(navIdent = "Z994363"),
            resultat = SøknadsbehandlingsresultatType.INNVILGELSE,
        )
        val behandling = sak.rammebehandlinger.single()
        sak.hentAttesterbarBehandling(behandling.id)?.tildeltIdent shouldBe "Z994363"
    }

    @Test
    fun `maskin uten testident får 403 når behandlingen er tildelt systemidenten`() = medMaskinrute { kontekst ->
        val (sak, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        behandling.tildeltIdent shouldBe AUTOMATISK_SAKSBEHANDLER_ID
        val respons = client.post("/sak/${sak.id}/behandling/${behandling.id}/oppdaterSimulering") {
            bearerAuth("maskin")
        }
        respons.status shouldBe HttpStatusCode.Forbidden
        JSONObject(respons.bodyAsText()).getString("kode") shouldBe "ingen_tilgang"
    }

    @Test
    fun `maskin uten testident på ukjent behandling faller tilbake til standard testident og stoppes av domenet`() = medMaskinrute { kontekst ->
        val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        val respons = client.post("/sak/${sak.id}/behandling/${RammebehandlingId.random()}/oppdaterSimulering") {
            bearerAuth("maskin")
        }
        respons.status shouldBe HttpStatusCode.InternalServerError
    }

    @Test
    fun `maskin uten klient-ID får 403 på simulering før saken slås opp`() = medMaskinrute {
        val respons = client.post("/sak/${SakId.random()}/behandling/${RammebehandlingId.random()}/oppdaterSimulering") {
            bearerAuth("maskin-uten-klient")
        }
        respons.status shouldBe HttpStatusCode.Forbidden
        JSONObject(respons.bodyAsText()).getString("kode") shouldBe "ingen_tilgang"
    }

    @Test
    fun `maskin med testident som bare er beslutter, avvises ved simulering`() = medMaskinrute { kontekst ->
        val (sak, _, behandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        checkNotNull(taRammebehandlinger(kontekst, listOf(sak.id to behandling.id), ObjectMother.saksbehandler(navIdent = "Z994363")))
        val respons = client.post("/sak/${sak.id}/behandling/${behandling.id}/oppdaterSimulering?testident=Z994363") {
            bearerAuth("maskin")
        }
        respons.status shouldBe HttpStatusCode.Forbidden
    }

    @Test
    fun `maskin med annen testident avvises av domenet, og ugyldig ident gir 400`() = medMaskinrute { kontekst ->
        val (sak, _, behandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        checkNotNull(taRammebehandlinger(kontekst, listOf(sak.id to behandling.id), ObjectMother.saksbehandler(navIdent = "Z994144")))
        val sti = "/sak/${sak.id}/behandling/${behandling.id}/oppdaterSimulering"
        client.post("$sti?testident=Z994127") { bearerAuth("maskin") }.status shouldBe HttpStatusCode.InternalServerError
        val ugyldig = client.post("$sti?testident=z12345") { bearerAuth("maskin") }
        ugyldig.status shouldBe HttpStatusCode.BadRequest
        JSONObject(ugyldig.bodyAsText()).getString("kode") shouldBe "ugyldig_testident"
    }

    @Test
    fun `saksbehandlertoken på simulering går gjennom persontilgangen`() = medMaskinrute { kontekst ->
        val (sak, _, behandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = kontekst, fnr = fnrMedMåned("32"))
        val saksbehandler = ObjectMother.saksbehandler()
        kontekst.leggTilBruker("saksbehandler", saksbehandler)
        checkNotNull(taRammebehandlinger(kontekst, listOf(sak.id to behandling.id), saksbehandler))
        kontekst.tilgangsmaskinFakeClient.leggTil(
            sak.fnr,
            Tilgangsvurdering.Avvist(
                årsak = TilgangsvurderingAvvistÅrsak.SKJERMET,
                begrunnelse = "Tilgang er avvist",
                metadata = AvvistMetadata(type = "test", avvisningskode = "test", navIdent = saksbehandler.navIdent, brukerIdent = sak.fnr),
            ),
        )
        val respons = client.post("/sak/${sak.id}/behandling/${behandling.id}/oppdaterSimulering") {
            bearerAuth("saksbehandler")
        }
        respons.status shouldBe HttpStatusCode.Forbidden
    }
}

/** Registrerer rutene fra utviklingsimaget med tjenestene i testkonteksten. */
fun Route.utviklingsruter(kontekst: ApplicationContext) = Utviklingsruter(
    sakService = kontekst.sakContext.sakService,
    utbetalingRepo = kontekst.utbetalingContext.utbetalingRepo,
    auditService = kontekst.personContext.auditService,
    tilgangskontrollService = kontekst.tilgangskontrollService,
    personService = kontekst.personContext.personService,
    utbetalingsoversiktklient = kontekst.utbetalingContext.utbetalingsoversiktklient,
    clock = kontekst.clock,
).registrer(this)

const val MASKINOPPSLAG_LOGGER = "no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.Maskinoppslag"

fun medMaskinrute(
    tilleggsruter: Route.(ApplicationContext) -> Unit = { utviklingsruter(it) },
    test: suspend ApplicationTestBuilder.(TestApplicationContextMedInMemoryDb) -> Unit,
) {
    val texasClient = object : TexasClientFake(fixedClock) {
        override suspend fun introspectToken(token: String, identityProvider: IdentityProvider): TexasIntrospectionResponse {
            if (identityProvider != IdentityProvider.AZUREAD || token !in setOf("maskin", "maskin-uten-klient", "maskin-med-blank-klient", "maskin-med-utbetaldata")) {
                return super.introspectToken(token, identityProvider)
            }
            val roller = if (token == "maskin-med-utbetaldata") listOf("hent_utbetaldata") else null
            return TexasIntrospectionResponse(
                active = true,
                error = null,
                groups = null,
                roles = roller,
                other = mutableMapOf(
                    "azp_name" to token,
                    "idtyp" to "app",
                ).apply {
                    when (token) {
                        "maskin", "maskin-med-utbetaldata" -> put("azp", "maskin-id")
                        "maskin-med-blank-klient" -> put("azp", " ")
                    }
                },
            )
        }
    }
    withTestApplicationContext(
        texasClient = texasClient,
        utviklingstilgang = true,
        tilleggsruter = tilleggsruter,
    ) { kontekst ->
        kontekst.leggTilTestidenterIEntra()
        test(kontekst)
    }
}

/** Rollene testidentene har i Entra i testene; `Z994380` og ukjente identer har ingen av appens roller. */
fun TestApplicationContextMedInMemoryDb.leggTilTestidenterIEntra() {
    fun gruppe(objectId: String) = EntraGruppe(id = UUID.fromString(objectId), navn = objectId)
    entraProxyFakeClient.leggTil("Z994144", gruppe(Configuration.roleSaksbehandler))
    entraProxyFakeClient.leggTil("Z994127", gruppe(Configuration.roleSaksbehandler), gruppe(Configuration.roleBeslutter))
    entraProxyFakeClient.leggTil("Z994363", gruppe(Configuration.roleBeslutter))
}

/** Lager en ident fra en generert ident med [måned] i sifrene for måned, der 32 eller høyere regnes som syntetisk i dev. */
fun fnrMedMåned(måned: String): Fnr = Fnr.fromString(Fnr.random().verdi.replaceRange(2, 4, måned))
