package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.left
import arrow.core.nonEmptyListOf
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandlingIverksatt
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.nyOpprettetMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OpprettMeldekortbehandlingerKommando.MeldeperiodeKjedeMedSakId
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.saksbehandler
import no.nav.tiltakspenger.saksbehandling.objectmothers.søknadsbehandlingIverksattMedMeldeperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOmgjøringInnvilgelse
import org.junit.jupiter.api.Test

class OpprettMeldekortbehandlingServiceTest {
    val førstePeriode = 6.januar(2025) til 19.januar(2025)
    val andrePeriode = førstePeriode.plus14Dager()
    val tredjePeriode = andrePeriode.plus14Dager()

    val totalPeriode = førstePeriode.fraOgMed til tredjePeriode.tilOgMed

    val innvilgelsesperioderTotal = innvilgelsesperioder(totalPeriode)

    @Test
    fun `Skal kunne opprette behandling på første kjede når den gir rett`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioderTotal,
            )

            val (oppdatertSak, meldekortbehandling) = tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ).getOrFail()

            oppdatertSak.meldekortbehandlinger.single() shouldBe meldekortbehandling
        }
    }

    @Test
    fun `Skal kunne opprette behandling på andre kjede når første kjede er ferdig behandlet`() {
        val clock = TikkendeKlokke(fixedClockAt(3.mars(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioderTotal,
            )

            tac.meldekortbehandlingIverksatt(
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
            )

            val (oppdatertSak, meldekortbehandling) = tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder[1].kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ).getOrFail()

            oppdatertSak.meldekortbehandlinger.size shouldBe 2
            oppdatertSak.meldekortbehandlinger.last() shouldBe meldekortbehandling
        }
    }

    @Test
    fun `Skal kunne opprette korrigering`() {
        val clock = TikkendeKlokke(fixedClockAt(3.mars(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioderTotal,
            )

            tac.meldekortbehandlingIverksatt(
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
            )

            val (oppdatertSak, meldekortbehandling) = tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ).getOrFail()

            meldekortbehandling.harKorrigering shouldBe true
            oppdatertSak.meldekortbehandlinger.size shouldBe 2
            oppdatertSak.meldekortbehandlinger.last() shouldBe meldekortbehandling
        }
    }

    @Test
    fun `Skal kunne opprette behandling på andre kjede når første kjede ikke gir rett`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandlingOgOmgjøringInnvilgelse(
                tac = tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioderTotal,
                omgjøringInnvilgelsesperioder = innvilgelsesperioder(andrePeriode),
            )!!

            val (oppdatertSak, meldekortbehandling) = tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder[1].kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ).getOrFail()

            oppdatertSak.meldekortbehandlinger.single() shouldBe meldekortbehandling
        }
    }

    @Test
    fun `Kan opprette behandling for meldeperiode uten rett`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandlingOgOmgjøringInnvilgelse(
                tac = tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioderTotal,
                omgjøringInnvilgelsesperioder = innvilgelsesperioder(andrePeriode),
            )!!

            tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ).getOrFail()
        }
    }

    @Test
    fun `Kan opprette behandling på øvrige kjeder selv om det finnes en åpen behandling`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioderTotal,
            )

            val opptattKjedeId = sak.meldeperiodeKjeder.first().kjedeId

            tac.nyOpprettetMeldekortbehandling(
                kjedeId = opptattKjedeId,
                sakId = sak.id,
            )

            sak.meldeperiodeKjeder.filterNot { it.kjedeId == opptattKjedeId }.forEach {
                tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                    OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                        sakId = sak.id,
                        kjedeId = it.kjedeId,
                        saksbehandler = saksbehandler(),
                        klagebehandlingId = null,
                    ),
                ).getOrFail()
            }
        }
    }

    @Test
    fun `Kan ikke opprette behandling på en kjede som allerede har en åpen behandling`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioderTotal,
            )

            val kjedeId = sak.meldeperiodeKjeder.first().kjedeId

            tac.nyOpprettetMeldekortbehandling(
                kjedeId = kjedeId,
                sakId = sak.id,
            )

            tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ) shouldBe KanIkkeOppretteMeldekortbehandling.KjedeErUnderBehandling(setOf(kjedeId)).left()
        }
    }

    @Test
    fun `Kan ikke opprette behandling når det finnes en åpen behandling som kan tas`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioderTotal,
            )

            val kjedeId = sak.meldeperiodeKjeder.first().kjedeId

            val (_, nyBehandling) = tac.nyOpprettetMeldekortbehandling(
                kjedeId = kjedeId,
                sakId = sak.id,
            )

            tac.meldekortContext.leggTilbakeMeldekortbehandlingService.leggTilbakeMeldekortbehandling(
                sakId = sak.id,
                meldekortId = nyBehandling.id,
                saksbehandler = saksbehandler(navIdent = nyBehandling.saksbehandler!!),
            )

            tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ) shouldBe KanIkkeOppretteMeldekortbehandling.KjedeErUnderBehandling(setOf(kjedeId)).left()
        }
    }

    @Test
    fun `Skal ikke opprette behandling når den automatiske behandlingen tar kjeden samtidig`() {
        // Jobben behandler bare meldekort på hverdager innenfor økonomisystemets åpningstider.
        val clock = TikkendeKlokke(fixedClockAt(1.april(2025).atTime(12, 0)))
        withTestApplicationContext(clock = clock) { tac ->
            val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                periode = 6.januar(2025) til 31.mars(2025),
                clock = clock,
            )
            val kjede = sak.meldeperiodeKjeder.first()
            val brukersMeldekort = ObjectMother.brukersMeldekort(
                behandlesAutomatisk = true,
                sakId = sak.id,
                meldeperiode = kjede.hentSisteMeldeperiode(),
                mottatt = nå(clock),
            )
            tac.meldekortContext.brukersMeldekortRepo.lagre(brukersMeldekort)

            // Saken er hentet med meldekortet ubehandlet, og jobben behandler det mens Nav-kontoret slås opp.
            tac.oppfølgingskontorKlient.underOppslag = {
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)
            }

            tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandling(
                OpprettMeldekortbehandlingService.OpprettMeldekortbehandlingKommando(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                    saksbehandler = saksbehandler(),
                    klagebehandlingId = null,
                ),
            ) shouldBe KanIkkeOppretteMeldekortbehandling.KjedeBleTattSamtidig(setOf(kjede.kjedeId)).left()

            val automatisk = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
            automatisk.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.behandlingId shouldBe automatisk.id
        }
    }

    @Test
    fun `Skal ikke opprette noen av behandlingene når den automatiske behandlingen tar en kjede på én av sakene samtidig`() {
        // Jobben behandler bare meldekort på hverdager innenfor økonomisystemets åpningstider.
        val clock = TikkendeKlokke(fixedClockAt(1.april(2025).atTime(12, 0)))
        withTestApplicationContext(clock = clock) { tac ->
            val periode = 6.januar(2025) til 31.mars(2025)
            val sakMedAutomatiskBehandling = tac.søknadsbehandlingIverksattMedMeldeperioder(periode = periode, clock = clock)
            val ledigSak = tac.søknadsbehandlingIverksattMedMeldeperioder(periode = periode, clock = clock)
            val tattKjede = sakMedAutomatiskBehandling.meldeperiodeKjeder.first()
            val brukersMeldekort = ObjectMother.brukersMeldekort(
                behandlesAutomatisk = true,
                sakId = sakMedAutomatiskBehandling.id,
                meldeperiode = tattKjede.hentSisteMeldeperiode(),
                mottatt = nå(clock),
            )
            tac.meldekortContext.brukersMeldekortRepo.lagre(brukersMeldekort)

            // Saken er hentet med meldekortet ubehandlet, og jobben behandler det mens Nav-kontoret slås opp for den første saken.
            tac.oppfølgingskontorKlient.underOppslag = {
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)
            }

            tac.meldekortContext.opprettMeldekortbehandlingService.opprettBehandlinger(
                OpprettMeldekortbehandlingerKommando(
                    saksbehandler = saksbehandler(),
                    kjeder = nonEmptyListOf(
                        MeldeperiodeKjedeMedSakId(sakMedAutomatiskBehandling.id, tattKjede.kjedeId),
                        MeldeperiodeKjedeMedSakId(ledigSak.id, ledigSak.meldeperiodeKjeder.first().kjedeId),
                    ),
                ),
            ) shouldBe KanIkkeOppretteMeldekortbehandling.KjedeBleTattSamtidig(setOf(tattKjede.kjedeId)).left()

            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(ledigSak.id) shouldBe null
            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sakMedAutomatiskBehandling.id)!!
                .single().shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
        }
    }
}
