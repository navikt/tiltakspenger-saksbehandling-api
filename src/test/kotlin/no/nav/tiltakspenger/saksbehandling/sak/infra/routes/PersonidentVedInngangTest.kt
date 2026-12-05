package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.server.testing.ApplicationTestBuilder
import io.mockk.every
import io.mockk.mockkObject
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.dev.person.erSyntetisk
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.toSøknadstiltak
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentEllerOpprettSakForSystembruker
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startBehandlingAvManueltRegistrertSøknad
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.søknadsforespørsel
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated

@Isolated("Bruker utviklingsmiljøets identregel i den vanlige applikasjonen.")
class PersonidentVedInngangTest {
    @Test
    fun `ordinær personident avvises før saksopprettelse`() = medIdentregel {
        withTestApplicationContextAndPostgres { tac ->
            val ordinær = fnrMedMåned("31")
            val system = tac.lagToken()
            val saksbehandler = tac.lagToken()
            tac.leggTilBruker(system, ObjectMother.systembrukerHentEllerOpprettSakOgLagreSoknad())
            tac.leggTilBruker(saksbehandler, ObjectMother.saksbehandler())

            val fnr = """{"fnr":"${ordinær.verdi}"}"""
            avvis("/saksnummer", fnr, system, ordinær)
            avvis("/sak", fnr, saksbehandler, ordinær, metode = HttpMethod.PUT)
            tac.sakContext.sakRepo.hentForFnr(ordinær) shouldBe null
        }
    }

    @Test
    fun `sak med ordinær personident som allerede er lagret, kan fortsatt hentes`() {
        withTestApplicationContextAndPostgres { tac ->
            val ordinær = fnrMedMåned("31")
            val saksbehandler = tac.lagToken()
            tac.leggTilBruker(saksbehandler, ObjectMother.saksbehandler())
            tac.tilgangsmaskinFakeClient.leggTil(ordinær, Tilgangsvurdering.Godkjent)
            val saksnummer = hentEllerOpprettSakForSystembruker(tac, ordinær)
            mockkObject(Configuration) {
                every { Configuration.tillaterIdent(any()) } answers { firstArg<Fnr>().erSyntetisk() }
                hentEllerOpprettSakForSystembruker(tac, ordinær) shouldBe saksnummer
                val fnr = """{"fnr":"${ordinær.verdi}"}"""
                listOf(HttpMethod.POST, HttpMethod.PUT).forEach { metode ->
                    val svar = defaultRequestWithAssertions(metode, "/sak", jwt = saksbehandler, forventet = ForventetRespons(status = 200), body = fnr)
                    svar.body!! shouldContain saksnummer.verdi
                }
            }
        }
    }

    @Test
    fun `ordinært barn avvises før søknad og deltakelse lagres`() = medIdentregel {
        withTestApplicationContextAndPostgres { tac ->
            val ordinær = fnrMedMåned("31")
            val søker = fnrMedMåned("32")
            val system = tac.lagToken()
            tac.leggTilBruker(system, ObjectMother.systembrukerHentEllerOpprettSakOgLagreSoknad())
            val saksnummer = hentEllerOpprettSakForSystembruker(tac, søker)
            tac.tilgangsmaskinFakeClient.leggTil(søker, Tilgangsvurdering.Godkjent)
            val tiltak = tac.tiltaksdeltakelse()
            val digital = søknadsforespørsel(clock = tac.clock, saksnummer = saksnummer.verdi, fnr = søker.verdi, tiltaksdeltakelse = tiltak.toSøknadstiltak(), tiltakstypekode = tiltak.tiltakstype.name)
            val barn = """{"fnr":"${ordinær.verdi}","fornavn":"Test","etternavn":"Barn","fødselsdato":"2015-01-01","oppholderSegIEØS":{"svar":"Ja"}}"""
            listOf("barnetilleggPdl", "barnetilleggManuelle").forEach { felt ->
                avvis("/soknad", digital.replace(""""$felt": []""", """"$felt": [$barn]"""), system, ordinær)
                val papirbarn = """[{"fnr":"${ordinær.verdi}","fødselsdato":"2015-01-01","oppholdssted":{"svar":"IKKE_BESVART"}}]"""
                startBehandlingAvManueltRegistrertSøknad(
                    tac,
                    saksnummer,
                    tiltakJson = """{"eksternDeltakelseId":"${tiltak.eksternDeltakelseId}","deltakelseFraOgMed":"2025-01-01","deltakelseTilOgMed":"2025-01-31","tiltakskodeFraKilden":"TEST","typeNavn":"Test"}""",
                    barnetilleggPdlJson = if (felt == "barnetilleggPdl") papirbarn else "[]",
                    barnetilleggManuelleJson = if (felt == "barnetilleggManuelle") papirbarn else "[]",
                    forventet = ForventetRespons(status = 403),
                )
            }
            tac.tiltakContext.tiltaksdeltakerRepo.hentInternId(tiltak.eksternDeltakelseId) shouldBe null
            tac.sakContext.sakRepo.hentForSaksnummer(saksnummer)!!.søknader.size shouldBe 0
        }
    }

    @Test
    fun `ordinært barn avvises ved manuell rammebehandling`() = medIdentregel {
        withTestApplicationContextAndPostgres { tac ->
            val ordinær = fnrMedMåned("31")
            val søker = fnrMedMåned("32")
            val saksbehandler = tac.lagToken()
            tac.leggTilBruker(saksbehandler, ObjectMother.saksbehandler())
            val saksnummer = hentEllerOpprettSakForSystembruker(tac, søker)
            tac.tilgangsmaskinFakeClient.leggTil(søker, Tilgangsvurdering.Godkjent)
            val sak = tac.sakContext.sakRepo.hentForSaksnummer(saksnummer)!!
            val tiltak = tac.tiltaksdeltakelse()
            val behandling = "/sak/${sak.id}/behandling/${RammebehandlingId.random()}"
            avvis(
                "$behandling/forhandsvis",
                """{"resultat":"FORLENGELSE","innvilgelsesperioder":{"tiltak":[{"internDeltakelseId":"${tiltak.internDeltakelseId}","perioder":[{"periode":{"fraOgMed":"2025-01-01","tilOgMed":"2025-01-31"}}]}],"antallDagerPerMeldeperiode":[{"periode":{"fraOgMed":"2025-01-01","tilOgMed":"2025-01-31"},"antallDagerPerMeldeperiode":10}]},"barnetillegg":{"barn":[{"fnr":"${ordinær.verdi}","fødselsdato":"2015-01-01","kilde":"SAKSBEHANDLER"}]}}""",
                saksbehandler,
                ordinær,
            )
        }
    }

    private fun medIdentregel(test: () -> Unit) = mockkObject(Configuration) {
        every { Configuration.tillaterIdent(any()) } answers { firstArg<Fnr>().erSyntetisk() }
        test()
    }

    private suspend fun ApplicationTestBuilder.avvis(
        sti: String,
        data: String,
        token: String,
        ordinær: Fnr,
        metode: HttpMethod = HttpMethod.POST,
    ) {
        val svar = defaultRequestWithAssertions(metode, sti, jwt = token, forventet = ForventetRespons(status = 403), body = data)
        svar.body!! shouldContain "ikke_syntetisk_ident"
        svar.body!! shouldNotContain ordinær.verdi
    }
}
