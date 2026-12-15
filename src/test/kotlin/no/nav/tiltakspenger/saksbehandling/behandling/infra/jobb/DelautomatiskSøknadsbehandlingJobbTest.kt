package no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb

import arrow.core.left
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Oppgavebehov
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.AUTOMATISK_SAKSBEHANDLER
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.journalføring.JournalpostId
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.OppgaveFakeKlient
import no.nav.tiltakspenger.saksbehandling.person.Adressebeskyttelse
import no.nav.tiltakspenger.saksbehandling.person.infra.http.FellesFakeSkjermingsklient
import no.nav.tiltakspenger.saksbehandling.person.infra.http.PersonFakeKlient
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgSøknad
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingOgAvbryt
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandling
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.UngSakFakeKlient
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDateTime

/**
 * Tilstanden bygges gjennom prodstiene: søknaden kommer inn på søknadsruta, og jobben kjøres slik den kjøres i nais.
 * Tjenestene jobben kaller er de ekte, ikke mocks, slik at testene sier noe om utfallet og ikke bare om hvilke kall som ble gjort.
 */
class DelautomatiskSøknadsbehandlingJobbTest {

    @ParameterizedTest
    @CsvSource(
        "FORTROLIG, false",
        "STRENGT_FORTROLIG, false",
        "STRENGT_FORTROLIG_UTLAND, false",
        "UGRADERT, true",
    )
    fun `beskyttet søker får Gosys-oppgave uten lagring i ekstern_oppgave`(
        adressebeskyttelse: Adressebeskyttelse,
        skjermet: Boolean,
    ) {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, søknad) = opprettSakOgSøknad(tac = tac, fnr = ObjectMother.gyldigFnr())
            (tac.personContext.personKlient as PersonFakeKlient).leggTilPersonopplysning(
                sak.fnr,
                ObjectMother.personopplysningKjedeligFyr(
                    fnr = sak.fnr,
                    adressebeskyttelse = adressebeskyttelse,
                ),
            )
            (tac.personContext.fellesSkjermingsklient as FellesFakeSkjermingsklient).leggTil(sak.fnr, skjermet)
            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            (tac.oppgaveKlient as OppgaveFakeKlient).opprettedeOppgaveIder.size shouldBe 1
            tac.eksternOppgaveRepo.hentForSakId(sak.id) shouldBe emptyList()
            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.single().status shouldBe
                Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING

            // Kode 6/7 og skjermede behandles av egne enheter som jobber i Gosys og ikke følger med på benken i TP-sak.
            // Oppgaven er derfor varselet deres om at det har kommet en søknad.
            // Vi setter ikke enhet, så oppgavetjenesten ruter oppgaven til riktig spesialenhet ut fra personen.
            (tac.oppgaveKlient as OppgaveFakeKlient).opprettedeOppgaverMedJournalpost.single().also {
                it.oppgavebehov shouldBe Oppgavebehov.NY_SOKNAD
                it.fnr shouldBe søknad.fnr
                it.journalpostId shouldBe JournalpostId(søknad.journalpostId)
            }
        }
    }

    @Test
    fun `oppgavefeil lar søknaden vente uten behandling eller ekstern oppgave`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, søknad) = opprettSakOgSøknad(tac = tac, fnr = ObjectMother.gyldigFnr())
            (tac.personContext.fellesSkjermingsklient as FellesFakeSkjermingsklient).leggTil(sak.fnr, true)
            val klient = tac.oppgaveKlient as OppgaveFakeKlient
            klient.opprettOppgaveResponse = ObjectMother.httpKlientUventetStatus().left()

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            tac.eksternOppgaveRepo.hentForSakId(sak.id) shouldBe emptyList()
            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger shouldBe emptyList()

            klient.opprettOppgaveResponse = null
            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            klient.opprettedeOppgaveIder.size shouldBe 1
            tac.eksternOppgaveRepo.hentForSakId(sak.id) shouldBe emptyList()
            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.size shouldBe 1
        }
    }

    @Test
    fun `opprettSøknadsbehandlingForSøknad - åpen søknad uten behandling - oppretter automatisk behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, søknad) = opprettSakOgSøknad(tac = tac)

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            val rammebehandlinger = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger
            rammebehandlinger.size shouldBe 1
            val behandling = rammebehandlinger.single()
            behandling.shouldBeInstanceOf<Søknadsbehandling>()
            behandling.søknad.id shouldBe søknad.id
            behandling.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
            tac.eksternOppgaveRepo.hentForSakId(sak.id) shouldBe emptyList()
        }
    }

    /**
     * Søkere uten adressebeskyttelse og skjerming behandles på benken i TP-sak, så vi oppretter ingen Gosys-oppgave for dem i dag.
     * Testen pinner dagens oppførsel og forventes å feile når #94 innfører statusoppgave for alle søknader.
     * Da må den oppdateres til den nye oppførselen.
     */
    @Test
    fun `opprettSøknadsbehandlingForSøknad - vanlig søker - oppretter ingen Gosys-oppgave`() {
        withTestApplicationContextAndPostgres { tac ->
            // opprettSakOgSøknad legger søkeren inn som ugradert, og skjermingsfaken svarer ikke skjermet som standard.
            val (sak, søknad) = opprettSakOgSøknad(tac = tac)

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            // Behandlingen opprettes som vanlig, slik at testen ikke består fordi jobben stoppet tidlig.
            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.single().status shouldBe
                Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING

            (tac.oppgaveKlient as OppgaveFakeKlient).opprettedeOppgaveIder shouldBe emptyList()
        }
    }

    /**
     * En avbrutt søknad uten behandling finnes ikke i prod: søknaden avbrytes gjennom avbryt-ruta, som krever en behandling å avbryte.
     * Vi bygger derfor tilstanden slik den faktisk oppstår - behandling og søknad avbrytes sammen - og sjekker at jobben lar den ligge.
     */
    @Test
    fun `opprettSøknadsbehandlingForSøknad - avbrutt søknad - oppretter ikke behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, søknad) = opprettSøknadsbehandlingOgAvbryt(tac = tac)!!

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            val rammebehandlinger = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger
            rammebehandlinger.size shouldBe 1
            rammebehandlinger.single().status shouldBe Rammebehandlingsstatus.AVBRUTT
        }
    }

    @Test
    fun `opprettSøknadsbehandlingForSøknad - søknad med åpen behandling - oppretter ikke ny behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, søknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = tac)

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.opprettSøknadsbehandlingForSøknad(søknad.id)

            val rammebehandlinger = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger
            rammebehandlinger.size shouldBe 1
            rammebehandlinger.single().id shouldBe behandling.id
        }
    }

    @Test
    fun `automatiskBehandleSøknadsbehandling - behandling under automatisk behandling - behandles ferdig`() {
        withTestApplicationContextAndPostgres { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = tac)

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            val behandlet = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            behandlet.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            behandlet.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER.navIdent
        }
    }

    @Test
    fun `automatiskBehandleSøknadsbehandling - behandling under manuell behandling - hoppes over`() {
        withTestApplicationContextAndPostgres { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderBehandling(tac = tac)

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            val uendret = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            uendret.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
            uendret.saksbehandler shouldBe behandling.saksbehandler
        }
    }

    /**
     * Tiltaket har ikke startet, så første kjøring setter behandlingen på vent til startdatoen.
     * Andre kjøring skal la den ligge, siden `venterTil` ikke er passert.
     */
    @Test
    fun `automatiskBehandleSøknadsbehandling - venter til er ikke passert - hoppes over`() {
        val klokke = TikkendeKlokke(fixedClockAt(1.mai(2025)))
        withTestApplicationContextAndPostgres(clock = klokke) { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelseSomIkkeHarStartet(),
            )

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            val påVent = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            påVent.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
            påVent.ventestatus.erSattPåVent shouldBe true
            påVent.venterTil shouldBe 1.juni(2025).atTime(6, 0)
            hentSakForSaksnummer(tac = tac, saksnummer = påVent.saksnummer)!!
                .getJSONArray("rammebehandlinger")
                .getJSONObject(0)
                .also { behandlingJson ->
                    LocalDateTime.parse(behandlingJson.getString("venterTil")) shouldBe 1.juni(2025).atTime(6, 0)
                    behandlingJson.getJSONArray("ventestatus").getJSONObject(0).isNull("frist") shouldBe true
                }

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            val fortsattPåVent = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            fortsattPåVent.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
            fortsattPåVent.ventestatus.erSattPåVent shouldBe true
            fortsattPåVent.sistEndret shouldBe påVent.sistEndret
        }
    }

    @Test
    fun `automatiskBehandleSøknadsbehandling - venter til er passert - oppdaterer saksopplysninger og behandler`() {
        val klokke = TikkendeKlokke(fixedClockAt(1.mai(2025)))
        withTestApplicationContextAndPostgres(clock = klokke) { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelseSomIkkeHarStartet(),
            )
            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)
            val påVent = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            påVent.ventestatus.erSattPåVent shouldBe true

            klokke.spolTil(2.juni(2025))

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            val gjenopptatt = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            gjenopptatt.ventestatus.erSattPåVent shouldBe false
            gjenopptatt.status shouldNotBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
        }
    }

    @Test
    fun `automatiskBehandleSøknadsbehandling - ytelse kommer til mens behandlingen venter - manuell behandling`() {
        val klokke = TikkendeKlokke(fixedClockAt(1.mai(2025)))
        withTestApplicationContextAndPostgres(clock = klokke) { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelseSomIkkeHarStartet(),
            )
            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)
            val påVent = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id)
            påVent.ventestatus.erSattPåVent shouldBe true

            tac.leggTilYtelserFraUtbetaldata(
                fnr = påVent.fnr,
                ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.mai(2025) til 2.juni(2025)))),
            )

            klokke.spolTil(2.juni(2025))

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            (tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling).also { rammebehandling ->
                rammebehandling.ventestatus.erSattPåVent shouldBe false
                rammebehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
                rammebehandling.manueltBehandlesGrunner shouldBe listOf(
                    ManueltBehandlesGrunn.SAKSOPPLYSNING_HAR_IKKE_DELTATT_PA_TILTAK,
                    ManueltBehandlesGrunn.SAKSOPPLYSNING_ANDRE_YTELSER,
                )
            }
        }
    }

    @Test
    fun `automatiskBehandleSøknadsbehandling - aktivitetspenger fra ung-sak - manuell behandling`() {
        val klokke = TikkendeKlokke(fixedClockAt(1.mai(2025)))
        withTestApplicationContextAndPostgres(clock = klokke) { tac ->
            val fnr = Fnr.random()
            val tiltaksperiode = 1.april(2025) til 30.april(2025)

            val ungSakYtelse = Ytelse.Kjent(
                ytelsetype = Ytelsetype.AKTIVITETSPENGER,
                kildetekst = "AKTIVITETSPENGER",
                perioder = listOf(
                    tiltaksperiode,
                ),
            )

            tac.leggTilYtelserFraUngSak(fnr, listOf(ungSakYtelse))

            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                fnr = fnr,
                tiltaksdeltakelse = tac.tiltaksdeltakelse(periode = tiltaksperiode),
            )

            tac.søknadContext.delautomatiskSøknadsbehandlingJobb.automatiskBehandleSøknadsbehandling(behandling.id)

            tac.ungSakOppslag shouldBe listOf(
                UngSakFakeKlient.Oppslag(fnr, periode = 1.mars(2025) til 30.april(2025)),
            )

            (tac.behandlingContext.rammebehandlingRepo.hent(behandlingId = behandling.id) as Søknadsbehandling).also { rammebehandling ->
                rammebehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
                rammebehandling.manueltBehandlesGrunner shouldBe listOf(
                    ManueltBehandlesGrunn.SAKSOPPLYSNING_ANDRE_YTELSER,
                )
                rammebehandling.saksopplysninger.ytelser.value shouldBe listOf(ungSakYtelse)
                rammebehandling.saksopplysninger.ytelser.oppslagsperiode shouldBe (1.mars(2025) til 30.april(2025))
            }
        }
    }
}

/**
 * Tiltaksdeltakelse som starter etter klokka i testen, slik at [no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskBehandlingService] setter behandlingen på vent.
 */
private fun TestApplicationContext.tiltaksdeltakelseSomIkkeHarStartet() =
    tiltaksdeltakelse(
        periode = 1.juni(2025) til 30.juni(2025),
        status = TiltakDeltakerstatus.VenterPåOppstart,
    )
