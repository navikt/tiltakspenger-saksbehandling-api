package no.nav.tiltakspenger.saksbehandling.benk.infra.routes

import arrow.core.left
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.json.objectMapper
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.AvvistMetadata
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollFeil
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangsvurderingAvvistÅrsak
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.infra.TilgangsmaskinFakeTestClient
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.person.Adressebeskyttelse
import no.nav.tiltakspenger.saksbehandling.person.infra.http.FellesFakeSkjermingsklient
import no.nav.tiltakspenger.saksbehandling.person.infra.http.PersonFakeKlient
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendSøknadsbehandlingTilBeslutning
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode

/**
 * Prodstien til benk v2: én post per fane under `/benk` gir fanen pluss antallet i alle fanene.
 *
 * Testen pinner json-en, fordi det er den som er kontrakten mot frontendens `lib/benk/v2/typer`.
 * Kjører isolert, siden benken leser hele skjemaet og ellers ville se andre testers saker.
 */
class HentBenkRouteTest {

    private val saksbehandler = ObjectMother.saksbehandler(navIdent = "Z999801")

    @Test
    @IsolatedDatabaseTest
    fun `søknadsfanen svarer med fanen, antall per fane og oversikten`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, søknad, behandling) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            val respons = hentBenk(tac, "/benk/soknader", """{"sortering": "kravtidspunkt,ASC"}""")

            respons shouldEqualJson """
                {
                  "harTilgang": true,
                  "tab": "SØKNADER",
                  "antallPerTab": {
                    "SØKNADER": 1,
                    "REVURDERINGER": 0,
                    "MELDEKORT": 0,
                    "KLAGE": 0,
                    "TILBAKEKREVING": 0,
                    "MINE": 0
                  },
                  "antallKlarPerTab": {
                    "SØKNADER": {"klarTilBehandling": 1, "klarTilBeslutning": 0},
                    "REVURDERINGER": {"klarTilBehandling": 0, "klarTilBeslutning": 0},
                    "MELDEKORT": {"klarTilBehandling": 0, "klarTilBeslutning": 0},
                    "KLAGE": {"klarTilBehandling": 0, "klarTilBeslutning": 0},
                    "TILBAKEKREVING": {"klarTilBehandling": 0, "klarTilBeslutning": 0},
                    "MINE": {"klarTilBehandling": 0, "klarTilBeslutning": 0}
                  },
                  "oversikt": {
                    "behandlinger": [
                      {
                        "type": "SØKNADSBEHANDLING",
                        "id": "${behandling.id}",
                        "sakId": {"verdi": "${sak.id}", "erSladdet": false},
                        "fnr": {"verdi": "${søknad.fnr.verdi}", "erSladdet": false},
                        "saksnummer": {"verdi": "${sak.saksnummer.verdi}", "erSladdet": false},
                        "startet": "${behandling.opprettet}",
                        "sistEndret": "${behandling.sistEndret}",
                        "saksbehandler": null,
                        "beslutter": null,
                        "erUnderkjent": false,
                        "ventestatus": {
                          "erSattPåVent": false,
                          "begrunnelse": {"verdi": null, "erSladdet": false},
                          "frist": null,
                          "venterTil": null
                        },
                        "tilgang": {
                          "vurdering": "HAR_TILGANG",
                          "grunn": null
                        },
                        "personmarkører": {
                          "skjermet": false,
                          "kode6": false,
                          "kode7": false
                        },
                        "status": "KLAR_TIL_BEHANDLING",
                        "søknadstype": "DIGITAL",
                        "kravtidspunkt": "${søknad.mottatt}",
                        "resultat": "IKKE_VALGT",
                        "vedtaksperiode": null,
                        "prioritering": null,
                        "gyldigeKommandoer": ["TildelSaksbehandler"]
                      }
                    ],
                    "totalAntall": 1,
                    "totalAntallUfiltrert": 1,
                    "oppsummering": {
                      "antallMedTilgang": 1,
                      "antallUtenTilgang": 0,
                      "antallSkjermet": 0,
                      "antallKode6": 0,
                      "antallKode7": 0
                    },
                    "side": 0,
                    "sideantall": 200,
                    "saksbehandlere": [],
                    "besluttere": []
                  },
                  "error": null
                }
            """.trimIndent()
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `filtre fra body slår gjennom til spørringen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler)

            hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"status": "UNDER_BEHANDLING"}}""",
            ).let { it.antallIOversikten() shouldBe 1 }
            hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"saksbehandler": "IKKE_TILDELT"}}""",
            ).let { it.antallIOversikten() shouldBe 2 }
            hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"saksbehandler": "IKKE_TILDELT_SAKSBEHANDLER"}}""",
            ).let { it.antallIOversikten() shouldBe 1 }
            hentBenk(tac, "/benk/soknader", """{}""").antallIOversikten() shouldBe 2
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `raden viser kommandoene den innloggede saksbehandleren kan utføre`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler)

            val respons = hentBenk(tac, "/benk/soknader", """{}""")

            objectMapper.readTree(respons)["oversikt"]["behandlinger"].single()["gyldigeKommandoer"]
                .toString() shouldEqualJson """["Saksbehandle", "LeggTilbakeSaksbehandler", "SettPåVent"]"""
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `raden viser prioriteringen med begrunnelse`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac = tac,
                saksbehandler = saksbehandler,
                prioriteringBegrunnelse = "Bruker står uten inntekt",
            )

            val respons = hentBenk(tac, "/benk/soknader", """{}""")

            objectMapper.readTree(respons)["oversikt"]["behandlinger"].single()["prioritering"]
                .toString() shouldEqualJson """{"begrunnelse": {"verdi": "Bruker står uten inntekt", "erSladdet": false}}"""
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `meldekortraden viser prioriteringen med begrunnelse`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                saksbehandler = saksbehandler,
                prioriteringBegrunnelse = "Bruker står uten inntekt",
            )!!

            val respons = hentBenk(tac, "/benk/meldekort", """{}""")

            objectMapper.readTree(respons)["oversikt"]["behandlinger"].single()["prioritering"]
                .toString() shouldEqualJson """{"begrunnelse": {"verdi": "Bruker står uten inntekt", "erSladdet": false}}"""
        }
    }

    /**
     * Fanenavnet og filterverdiene kommer fra en url brukeren kan redigere.
     * Da skal benken svare med en standardvisning og et error-felt frontenden kan vise, framfor en 400 og en tom side.
     */
    @Test
    @IsolatedDatabaseTest
    fun `feilskrevet fane i url-en gir søknadsfanen med error`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            val respons = hentBenk(tac, "/benk/tull", """{}""")

            respons.fane() shouldBe "SØKNADER"
            respons.antallIOversikten() shouldBe 1
            respons.error() shouldBe "Fanen finnes ikke, så søknadsfanen vises"
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `ugyldige filterverdier i body gir standardvisningen med error`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            val respons = hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"status": "TULL", "søknadstype": "TULL"}}""",
            )

            respons.fane() shouldBe "SØKNADER"
            respons.antallIOversikten() shouldBe 1
            respons.error() shouldBe "Noen av filterverdiene kunne ikke tolkes, så standardvisningen brukes"
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `ukjent sorteringskolonne gir default sortering uten error`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            val respons = hentBenk(tac, "/benk/soknader", """{"sortering": "drop_table,TULL"}""")

            respons.antallIOversikten() shouldBe 1
            respons.error() shouldBe null
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `bar benk-url svarer med søknadsfanen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            val respons = hentBenk(tac, "/benk", """{"tab": "SØKNADER"}""")

            respons.fane() shouldBe "SØKNADER"
            respons.antallIOversikten() shouldBe 1
            respons.error() shouldBe null
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `skjulEgneTilBeslutning tar bort behandlingene innlogget saksbehandler har sendt til beslutning`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            sendSøknadsbehandlingTilBeslutning(tac = tac, saksbehandler = saksbehandler)
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"skjulEgneTilBeslutning": true}}""",
            ).antallIOversikten() shouldBe 1
            hentBenk(tac, "/benk/soknader", """{}""").antallIOversikten() shouldBe 2
        }
    }

    /**
     * Markørene kommer fra regelen Tilgangsmaskinen avviste på, så de er bare satt for rader uten tilgang.
     * Benken gjør ingen oppslag mot PDL eller skjermingsregisteret.
     */
    @Test
    @IsolatedDatabaseTest
    fun `alle rader vises med tilgang, personmarkører og oppsummering`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sakMedTilgang) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            val avvisteSaker = listOf(
                TilgangsvurderingAvvistÅrsak.STRENGT_FORTROLIG,
                TilgangsvurderingAvvistÅrsak.FORTROLIG,
                TilgangsvurderingAvvistÅrsak.SKJERMET,
                TilgangsvurderingAvvistÅrsak.UKJENT,
            ).associateWith { årsak ->
                val fnr = Fnr.random()
                val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac, fnr = fnr)
                tac.tilgangsmaskinFakeClient.leggTil(
                    fnr,
                    Tilgangsvurdering.Avvist(
                        årsak = årsak,
                        begrunnelse = "Du har ikke tilgang",
                        metadata = AvvistMetadata(
                            type = "test",
                            avvisningskode = "test",
                            navIdent = "test",
                            brukerIdent = fnr,
                        ),
                    ),
                )
                sak
            }

            val respons = hentBenk(tac, "/benk/soknader", """{}""")

            objectMapper.readTree(respons)["oversikt"].let { oversikt ->
                oversikt["totalAntall"].asInt() shouldBe 5
                oversikt.has("antallFiltrertPgaTilgang") shouldBe false
                oversikt["behandlinger"].size() shouldBe 5
                oversikt["oppsummering"].toString() shouldEqualJson """
                    {
                      "antallMedTilgang": 1,
                      "antallUtenTilgang": 4,
                      "antallSkjermet": 1,
                      "antallKode6": 1,
                      "antallKode7": 1
                    }
                """.trimIndent()

                val radMedTilgang = oversikt.radMedTilgang()
                radMedTilgang["tilgang"].toString() shouldEqualJson """
                    {"vurdering": "HAR_TILGANG", "grunn": null}
                """.trimIndent()
                radMedTilgang["personmarkører"].toString() shouldEqualJson """
                    {"skjermet": false, "kode6": false, "kode7": false}
                """.trimIndent()
                radMedTilgang["fnr"]["erSladdet"].asBoolean() shouldBe false
                radMedTilgang["sakId"].toString() shouldEqualJson """{"verdi": "${sakMedTilgang.id}", "erSladdet": false}"""
                radMedTilgang["saksnummer"].toString() shouldEqualJson
                    """{"verdi": "${sakMedTilgang.saksnummer.verdi}", "erSladdet": false}"""

                // Wirenavnet er benkens egen kontrakt, så det står i klartekst her i stedet for å bli utledet av domeneenumen.
                val forventetÅrsaksnavn = mapOf(
                    TilgangsvurderingAvvistÅrsak.STRENGT_FORTROLIG to "STRENGT_FORTROLIG_ADRESSE",
                    TilgangsvurderingAvvistÅrsak.FORTROLIG to "FORTROLIG_ADRESSE",
                    TilgangsvurderingAvvistÅrsak.SKJERMET to "SKJERMET",
                    TilgangsvurderingAvvistÅrsak.UKJENT to "UKJENT",
                )

                mapOf(
                    TilgangsvurderingAvvistÅrsak.STRENGT_FORTROLIG to """{"skjermet": false, "kode6": true, "kode7": false}""",
                    TilgangsvurderingAvvistÅrsak.FORTROLIG to """{"skjermet": false, "kode6": false, "kode7": true}""",
                    TilgangsvurderingAvvistÅrsak.SKJERMET to """{"skjermet": true, "kode6": false, "kode7": false}""",
                    // En kode vi ikke kjenner, gir ingen markør; raden sladdes fordi tilgangen er avvist.
                    TilgangsvurderingAvvistÅrsak.UKJENT to """{"skjermet": false, "kode6": false, "kode7": false}""",
                ).forEach { (årsak, forventedeMarkører) ->
                    val rad = oversikt.radMedÅrsak(forventetÅrsaksnavn.getValue(årsak))
                    rad["tilgang"].toString() shouldEqualJson """
                        {
                          "vurdering": "HAR_IKKE_TILGANG",
                          "grunn": {"årsak": "${forventetÅrsaksnavn.getValue(årsak)}", "begrunnelse": "Du har ikke tilgang"}
                        }
                    """.trimIndent()
                    rad["personmarkører"].toString() shouldEqualJson forventedeMarkører
                    rad["fnr"].toString() shouldEqualJson """{"verdi": null, "erSladdet": true}"""
                    rad["ventestatus"]["begrunnelse"].toString() shouldEqualJson """{"verdi": null, "erSladdet": true}"""
                    rad["sakId"].toString() shouldEqualJson """{"verdi": null, "erSladdet": true}"""
                    rad["saksnummer"].toString() shouldEqualJson """{"verdi": null, "erSladdet": true}"""
                    rad["gyldigeKommandoer"].size() shouldBe 0
                }
            }

            // sakId og saksnummer er borte fra responsen, så radene uten tilgang kan ikke kobles til en sak.
            avvisteSaker.values.forEach {
                respons shouldNotContain it.id.toString()
                respons shouldNotContain it.saksnummer.verdi
            }
        }
    }

    /**
     * Veileder har ikke rolle for å se benken.
     * Ruten svarer dem med det tomme svaret så tidlig som mulig, uten databaseoppslag eller tilgangskall.
     */
    @Test
    @IsolatedDatabaseTest
    fun `brukere uten benkrolle får tomt svar`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            hentBenk(tac, "/benk/soknader", """{}""", saksbehandler = ObjectMother.veileder()).let {
                it shouldEqualJson """{"harTilgang": false}"""
            }
        }
    }

    /**
     * Saksbehandlerdekningen står i den pinned json-testen over, og `kanSeBenken` er rolletestet i SladdingTest.
     * Tilbakekreving testes ikke her, fordi rollen ikke er i `alleAdRoller` og derfor stoppes i autentiseringen med 403.
     */
    @Test
    @IsolatedDatabaseTest
    fun `beslutter kan se benken`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            hentBenk(tac, "/benk/soknader", """{}""", saksbehandler = ObjectMother.beslutter()).let {
                objectMapper.readTree(it)["harTilgang"].asBoolean() shouldBe true
                it.antallIOversikten() shouldBe 1
            }
        }
    }

    /**
     * Sidetallet gjenspeiles i responsen, og en side forbi slutten svarer med tom side — ikke en feil.
     * Et negativt sidetall fra en url brukeren kan redigere faller tilbake på side 0, slik de øvrige ugyldige verdiene gjør.
     */
    @Test
    @IsolatedDatabaseTest
    fun `sidetallet gjenspeiles i responsen, og ugyldig side faller tilbake på første side`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            hentBenk(tac, "/benk/soknader", """{"side": 1}""").let {
                objectMapper.readTree(it)["oversikt"].let { oversikt ->
                    oversikt["side"].asInt() shouldBe 1
                    oversikt["totalAntall"].asInt() shouldBe 1
                    oversikt["behandlinger"].size() shouldBe 0
                }
            }
            hentBenk(tac, "/benk/soknader", """{"side": -1}""").let {
                objectMapper.readTree(it)["oversikt"].let { oversikt ->
                    oversikt["side"].asInt() shouldBe 0
                    oversikt["behandlinger"].size() shouldBe 1
                }
                it.error() shouldBe null
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `alle fanene svarer`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            mapOf(
                "soknader" to "SØKNADER",
                "revurderinger" to "REVURDERINGER",
                "meldekort" to "MELDEKORT",
                "klage" to "KLAGE",
                "tilbakekreving" to "TILBAKEKREVING",
            ).forEach { (path, fane) ->
                hentBenk(tac, "/benk/$path", """{}""").let {
                    it.fane() shouldBe fane
                    it.antallIOversikten() shouldBe 0
                    it.error() shouldBe null
                }
            }
        }
    }

    /**
     * Mine-fanen svarer med én seksjon per fane i stedet for én oversikt, avgrenset til den innloggede.
     * Hver seksjon har fanens eget format, slik at frontenden kan bruke fanens tabell.
     */
    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen svarer med én seksjon per fane, avgrenset til innlogget`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac)

            hentBenk(tac, "/benk/mine", """{}""").let {
                it.fane() shouldBe "MINE"
                it.error() shouldBe null
                objectMapper.readTree(it).let { json ->
                    json["harTilgang"].asBoolean() shouldBe true
                    json["antallPerTab"]["MINE"].asInt() shouldBe 1
                    json["seksjoner"].seksjonsnavn() shouldBe listOf("SØKNADER", "REVURDERINGER", "MELDEKORT", "KLAGE", "TILBAKEKREVING")
                    json["seksjoner"]["SØKNADER"]["totalAntall"].asInt() shouldBe 1
                    json["seksjoner"]["SØKNADER"]["behandlinger"].single()["type"].asString() shouldBe "SØKNADSBEHANDLING"
                    json["seksjoner"]["REVURDERINGER"]["totalAntall"].asInt() shouldBe 0
                }
            }

            hentBenk(tac, "/benk/mine", """{"filters": {"seksjon": "KLAGE"}}""").let {
                it.error() shouldBe null
                objectMapper.readTree(it)["seksjoner"].seksjonsnavn() shouldBe listOf("KLAGE")
            }

            hentBenk(tac, "/benk/mine", """{"sortering": {"SØKNADER": "sist_endret,DESC"}}""").let {
                it.error() shouldBe null
                objectMapper.readTree(it)["seksjoner"]["SØKNADER"]["totalAntall"].asInt() shouldBe 1
            }

            // En annen saksbehandler ser sin egen rad på samme fane.
            hentBenk(tac, "/benk/mine", """{}""", saksbehandler = ObjectMother.saksbehandler()).let {
                objectMapper.readTree(it).let { json ->
                    json["antallPerTab"]["MINE"].asInt() shouldBe 1
                    json["seksjoner"]["SØKNADER"]["totalAntall"].asInt() shouldBe 1
                }
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `filteret på adressebeskyttelse og skjerming virker i mine-fanen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val fortrolig = Fnr.random()
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler)
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler, fnr = fortrolig)
            // Byggeren registrerer personen uten adressebeskyttelse, så den overstyres etterpå.
            (tac.personContext.personKlient as PersonFakeKlient).leggTilPersonopplysning(
                fnr = fortrolig,
                personopplysninger = ObjectMother.personopplysningKjedeligFyr(fnr = fortrolig, adressebeskyttelse = Adressebeskyttelse.FORTROLIG),
            )

            objectMapper.readTree(
                hentBenk(tac, "/benk/mine", """{"filters": {"beskyttelse": "ADRESSEBESKYTTET_ELLER_SKJERMET"}}"""),
            )["seksjoner"]["SØKNADER"].let {
                it["totalAntall"].asInt() shouldBe 1
                it["behandlinger"].single()["fnr"]["verdi"].asString() shouldBe fortrolig.verdi
                it["behandlinger"].single()["personmarkører"]["kode7"].asBoolean() shouldBe true
            }
            objectMapper.readTree(hentBenk(tac, "/benk/mine", """{}"""))["seksjoner"]["SØKNADER"]["totalAntall"].asInt() shouldBe 2
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen gir alle seksjonene med error når seksjonen er ugyldig`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            listOf("""{"filters": {"seksjon": "MINE"}}""", """{"filters": {"seksjon": "FINNES_IKKE"}}""").forEach { body ->
                hentBenk(tac, "/benk/mine", body).let {
                    it.fane() shouldBe "MINE"
                    it.error() shouldBe "Noen av filterverdiene kunne ikke tolkes, så standardvisningen brukes"
                    objectMapper.readTree(it)["seksjoner"].size() shouldBe 5
                }
            }
        }
    }

    /**
     * Seksjonene deler ett bulkkall mot Tilgangsmaskinen, og radene uten tilgang blir med - sladdet - slik som i fanene.
     */
    @Test
    @IsolatedDatabaseTest
    fun `mine-fanen tar med radene uten tilgang`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler)
            val fnrUtenTilgang = Fnr.random()
            opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(tac = tac, saksbehandler = saksbehandler, fnr = fnrUtenTilgang)
            tac.tilgangsmaskinFakeClient.leggTil(
                fnrUtenTilgang,
                Tilgangsvurdering.Avvist(
                    årsak = TilgangsvurderingAvvistÅrsak.SKJERMET,
                    begrunnelse = "Du har ikke tilgang",
                    metadata = AvvistMetadata(
                        type = "test",
                        avvisningskode = "test",
                        navIdent = "test",
                        brukerIdent = fnrUtenTilgang,
                    ),
                ),
            )

            objectMapper.readTree(hentBenk(tac, "/benk/mine", """{}"""))["seksjoner"]["SØKNADER"].let {
                it["totalAntall"].asInt() shouldBe 2
                it["behandlinger"].size() shouldBe 2
                it["oppsummering"]["antallSkjermet"].asInt() shouldBe 1
                it["oppsummering"]["antallUtenTilgang"].asInt() shouldBe 1
            }
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `filteret på adressebeskyttelse og skjerming viser bare personer med adressebeskyttelse eller skjerming`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val fortrolig = Fnr.random()
            val skjermet = Fnr.random()
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac, fnr = fortrolig)
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac, fnr = skjermet)
            // Byggeren registrerer personen uten adressebeskyttelse, så den overstyres etterpå.
            (tac.personContext.personKlient as PersonFakeKlient).leggTilPersonopplysning(
                fnr = fortrolig,
                personopplysninger = ObjectMother.personopplysningKjedeligFyr(fnr = fortrolig, adressebeskyttelse = Adressebeskyttelse.FORTROLIG),
            )
            (tac.personContext.fellesSkjermingsklient as FellesFakeSkjermingsklient).leggTil(skjermet, skjermet = true)

            val respons = hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"beskyttelse": "ADRESSEBESKYTTET_ELLER_SKJERMET"}}""",
            )

            respons.antallIOversikten() shouldBe 2
            objectMapper.readTree(respons)["oversikt"]["totalAntallUfiltrert"].asInt() shouldBe 3
            objectMapper.readTree(respons)["oversikt"].let { oversikt ->
                val rader = oversikt["behandlinger"].asSequence().associateBy { it["fnr"]["verdi"].asString() }
                rader.keys shouldBe setOf(fortrolig.verdi, skjermet.verdi)
                // Radene har tilgang, så markørene kommer fra oppslaget og telles ikke i oppsummeringen.
                rader.getValue(fortrolig.verdi)["personmarkører"].toString() shouldEqualJson """{"skjermet": false, "kode6": false, "kode7": true}"""
                rader.getValue(skjermet.verdi)["personmarkører"].toString() shouldEqualJson """{"skjermet": true, "kode6": false, "kode7": false}"""
                oversikt["oppsummering"]["antallKode7"].asInt() shouldBe 0
                oversikt["oppsummering"]["antallSkjermet"].asInt() shouldBe 0
            }
            hentBenk(tac, "/benk/soknader", """{}""").antallIOversikten() shouldBe 3
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `benken svarer 500 når oppslaget av adressebeskyttelse og skjerming feiler, men bare med filteret valgt`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            (tac.personContext.fellesSkjermingsklient as FellesFakeSkjermingsklient).feilVedBolkoppslag()

            hentBenk(
                tac,
                "/benk/soknader",
                """{"filters": {"beskyttelse": "ADRESSEBESKYTTET_ELLER_SKJERMET"}}""",
                forventet = ForventetRespons.json(
                    500,
                    """
                    {
                      "melding": "Noe gikk galt på serversiden",
                      "kode": "server_feil"
                    }
                    """.trimIndent(),
                    "application/json; charset=UTF-8",
                ),
            )
            hentBenk(tac, "/benk/soknader", """{}""").antallIOversikten() shouldBe 1
        }
    }

    /**
     * Uten en tilgangsvurdering vet vi ikke hvilke rader saksbehandleren har lov til å se.
     * Da svarer benken med en serverfeil framfor å vise radene.
     */
    @Test
    @IsolatedDatabaseTest
    fun `benken svarer 500 når tilgangskontrollen feiler`() {
        withTestApplicationContextAndPostgres(
            tilgangsmaskinFakeClient = object : TilgangsmaskinFakeTestClient() {
                override suspend fun harTilgangTilPersoner(
                    fnrs: List<Fnr>,
                    saksbehandlerToken: String,
                ) = TilgangskontrollFeil.ForMangeIdenter.left()
            },
            runIsolated = true,
        ) { tac ->
            opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            hentBenk(
                tac,
                "/benk/soknader",
                """{}""",
                forventet = ForventetRespons.json(
                    500,
                    """
                    {
                      "melding": "Noe gikk galt på serversiden",
                      "kode": "server_feil"
                    }
                    """.trimIndent(),
                    "application/json; charset=UTF-8",
                ),
            )
        }
    }

    private suspend fun ApplicationTestBuilder.hentBenk(
        tac: TestApplicationContextMedPostgres,
        path: String,
        body: String,
        saksbehandler: Saksbehandler = this@HentBenkRouteTest.saksbehandler,
        forventet: ForventetRespons = ForventetRespons(status = 200, contentType = "application/json; charset=UTF-8"),
    ): String {
        val jwt = tac.lagToken()
        tac.leggTilBruker(jwt, saksbehandler)
        return defaultRequestWithAssertions(
            HttpMethod.POST,
            path,
            jwt = jwt,
            forventet = forventet,
            body = body,
        ).body
    }

    /**
     * sakId er sladdet på radene uten tilgang, så de slås opp på tilgangsårsaken i stedet.
     * Årsakene er unike i testdataene.
     */
    private fun JsonNode.radMedÅrsak(årsak: String): JsonNode =
        this["behandlinger"].first { it["tilgang"]["grunn"].path("årsak").asString() == årsak }

    private fun JsonNode.radMedTilgang(): JsonNode =
        this["behandlinger"].single { it["tilgang"]["vurdering"].asString() == "HAR_TILGANG" }

    private fun JsonNode.seksjonsnavn(): List<String> = properties().map { it.key }

    private fun String.antallIOversikten(): Int = objectMapper.readTree(this)["oversikt"]["totalAntall"].asInt()

    private fun String.fane(): String = objectMapper.readTree(this)["tab"].stringValue()

    private fun String.error(): String? = objectMapper.readTree(this)["error"].stringValue()
}
