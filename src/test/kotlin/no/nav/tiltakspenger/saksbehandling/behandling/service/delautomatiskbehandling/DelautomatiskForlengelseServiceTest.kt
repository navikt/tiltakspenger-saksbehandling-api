package no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling

import arrow.core.nonEmptyListOf
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.august
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juli
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakstype
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.testdeltakelse
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaTPVedtak
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnMedBarnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV1
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV2
import no.nav.tiltakspenger.saksbehandling.barnetillegg.lagreBarnetilleggSomV1
import no.nav.tiltakspenger.saksbehandling.barnetillegg.tilBarnMedBarnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.BarnSomFyller16
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengerRammevedtak
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.SøknadsbehandlingsresultatType
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.fixedClockAt
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.MeldekortDagStatusDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO.OppdaterMeldekortdagDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO.OppdatertMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnMedBarnetillegg
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetillegg
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetilleggForBarnISøknaden
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetilleggMedIdent
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetilleggUtenIdent
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetilleggV2
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.OppgaveFakeKlient
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettOmgjøringInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgIverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settRammebehandlingPåVent
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.toggleKanSendeHelgForMeldekort
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.hentSaksstatistikk
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkhendelseType
import no.nav.tiltakspenger.saksbehandling.søknad.domene.BarnetilleggFraSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.IngenRelevantEndring
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.RevurderingOpprettet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simulering
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import org.junit.jupiter.api.Test
import java.time.LocalDate

class DelautomatiskForlengelseServiceTest {

    /**
     * Kjører [no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.OppdatertTiltaksdeltakelseJobb], som oppretter en forlengelse under automatisk behandling.
     */
    private suspend fun TestApplicationContextMedPostgres.opprettAutomatiskForlengelse(
        sak: Sak,
        tiltaksdeltakelse: TiltaksdeltakelseIntern,
        nåtilstand: TiltaksdeltakelseIntern,
    ): Revurdering {
        behandleEndring(sak, tiltaksdeltakelse, nåtilstand).shouldBeInstanceOf<RevurderingOpprettet>()

        return sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last().shouldBeInstanceOf<Revurdering>().also {
            it.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().innvilgelsesperioder.shouldBeNull()
            it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
            it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
        }
    }

    private suspend fun TestApplicationContextMedPostgres.behandleEndring(
        sak: Sak,
        tiltaksdeltakelse: TiltaksdeltakelseIntern,
        nåtilstand: TiltaksdeltakelseIntern,
    ): TiltaksdeltakelseEndringBehandlet {
        oppdaterTiltaksdeltakelse(sak.fnr, nåtilstand)
        tiltakContext.tiltaksdeltakerRepo.registrerUbehandletEndring(
            id = tiltaksdeltakelse.internDeltakelseId,
            sakId = sak.id,
            tidspunkt = nå(clock).minusMinutes(20),
        )
        val deltaker = tiltakContext.tiltaksdeltakerRepo
            .hentTiltaksdeltaker(tiltaksdeltakelse.eksternDeltakelseId).shouldNotBeNull()
        return behandlingContext.oppdatertTiltaksdeltakelseJobb.behandleDeltaker(deltaker).getOrFail()
    }

    /**
     * Kjører den automatiske behandlingen av forlengelsen.
     */
    private suspend fun TestApplicationContextMedPostgres.behandleForlengelseAutomatisk(revurdering: Revurdering) {
        behandlingContext.delautomatiskRevurderingJobb.automatiskBehandleRevurdering(revurdering.id)
    }

    private fun TestApplicationContextMedPostgres.hentRevurdering(sak: Sak, revurdering: Revurdering): Revurdering =
        sakContext.sakRepo.hentForSakId(sak.id)!!.hentRammebehandling(revurdering.id).shouldBeInstanceOf<Revurdering>()

    /**
     * Lagrer den siste automatiske forlengelsen på saken som revurdering til innvilgelse.
     * Slik ble automatiske forlengelser opprettet før de fikk eget resultat, og de som fortsatt er under automatisk behandling, skal behandles som før.
     */
    private fun TestApplicationContextMedPostgres.lagreSomRevurderingTilInnvilgelse(sak: Sak) {
        val revurdering = sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last().shouldBeInstanceOf<Revurdering>()
        behandlingContext.rammebehandlingRepo.lagre(revurdering.copy(resultat = Revurderingsresultat.Innvilgelse.empty))
    }

    /** Barna som fyller 16 år i forlengelsen, slik vedtaksbrevet forklarer dem. */
    private fun TestApplicationContextMedPostgres.barnSomFyller16(revurdering: Revurdering): BarnSomFyller16? {
        val forlengelse = revurdering.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>()
        val forlengetVedtak = sakContext.sakRepo.hentForSakId(revurdering.sakId)!!.rammevedtaksliste
            .hentRammevedtakForId(forlengelse.forlenger.rammevedtakId)
        return forlengelse.barnSomFyller16(forlengetVedtak)
    }

    private fun Revurdering.skalVæreOverlattTilSaksbehandler(vararg grunner: ManueltBehandlesGrunn) {
        status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
        saksbehandler.shouldBeNull()
        manueltBehandlesGrunner shouldBe grunner.toList()
        resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().innvilgelsesperioder.shouldBeNull()
    }

    @Test
    fun `deltakelsen er forlenget - fylles ut og sendes til beslutning av tp-sak`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak, _, vedtak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.beslutter.shouldBeNull()
                it.manueltBehandlesGrunner.shouldBeEmpty()
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldBe
                    "Automatisk behandlet.\nTiltaksdeltakelsen er forlenget til 30. juni 2025."
                it.skalSendeVedtaksbrev shouldBe true
                it.fritekstTilVedtaksbrev.shouldBeNull()
                it.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().forlenger shouldBe
                    ForlengerRammevedtak(rammevedtakId = vedtak.id, forlengesFraOgMed = 6.mai(2025))
                it.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (6.mai(2025) til 30.juni(2025))
                it.antallDagerPerMeldeperiode.shouldNotBeNull().verdier.distinct() shouldBe
                    vedtak.antallDagerPerMeldeperiode.shouldNotBeNull().verdier.distinct()
                it.barnetillegg.shouldNotBeNull().also { barnetillegg ->
                    it.barnetilleggsperioder.shouldNotBeNull().verdier.distinct() shouldBe listOf(AntallBarn.ZERO)
                    barnetillegg.begrunnelse.shouldBeNull()
                }
            }
        }
    }

    /**
     * Iverksetter en innvilgelse av deltakelsen, oppretter en forlengelse til 30. juni og registrerer [nåtilstand] før forlengelsen behandles.
     * Gir forlengelsen slik den er lagret etter den automatiske behandlingen.
     *
     * @param tidligereTilstand Deltakelsen slik den var da søknaden ble innvilget.
     * @param nåtilstand Deltakelsen slik den er registrert når forlengelsen behandles, eller null om den ikke lenger finnes.
     * @param barnFraSøknad Barna i søknaden som innvilges.
     * @param velgBarn Barna i søknaden det innvilges barnetillegg for, av dem som har rett i innvilgelsesperioden.
     * @param andreBarn Barn saksbehandler har lagt til selv i vedtaket.
     * @param antallBarnIVedtaketV1 Lagrer vedtakets barnetillegg som [BarnetilleggV1] med dette antallet barn i hele vedtaksperioden, slik eldre vedtak er lagret.
     * @param etterInnvilgelse Kjøres etter at søknaden er innvilget, før forlengelsen opprettes.
     * @param førBehandling Kjøres etter at forlengelsen er opprettet, før den behandles.
     */
    private suspend fun ApplicationTestBuilder.forlengOgBehandleAutomatisk(
        tac: TestApplicationContextMedPostgres,
        tidligereTilstand: (TiltaksdeltakelseIntern) -> TiltaksdeltakelseIntern = { it },
        nåtilstand: (TiltaksdeltakelseIntern) -> TiltaksdeltakelseIntern? = { it },
        barnFraSøknad: List<BarnetilleggFraSøknad> = emptyList(),
        velgBarn: (BarnetilleggFraSøknad) -> Boolean = { true },
        andreBarn: List<BarnMedBarnetillegg> = emptyList(),
        antallBarnIVedtaketV1: AntallBarn? = null,
        kanSendeHelg: Boolean = false,
        etterInnvilgelse: suspend ApplicationTestBuilder.(Sak) -> Unit = {},
        førBehandling: suspend ApplicationTestBuilder.(Sak) -> Unit = {},
    ): Revurdering {
        val deltakelse = tidligereTilstand(tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025)))
        val innvilgelsesperiode = deltakelse.lukketPeriode!!
        val (sak, _, vedtak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelse,
            innvilgelsesperioder = innvilgelsesperioder(innvilgelsesperiode, deltakelse),
            barnetillegg = barnetillegg(periode = innvilgelsesperiode, antallBarn = antallBarnIVedtaketV1 ?: AntallBarn.ZERO),
            barnFraSøknad = barnFraSøknad,
            barnetilleggForSøknad = barnetilleggForBarnISøknaden(nonEmptyListOf(innvilgelsesperiode), velgBarn = velgBarn, andreBarn = andreBarn)
                .takeIf { antallBarnIVedtaketV1 == null },
        )
        if (antallBarnIVedtaketV1 != null) {
            tac.lagreBarnetilleggSomV1(vedtak.rammebehandling.id)
        }
        if (kanSendeHelg) {
            toggleKanSendeHelgForMeldekort(tac, sak.id, kanSendeHelg = true)
        }
        etterInnvilgelse(sak)
        val forlenget = deltakelse.medPeriode(tilOgMed = 30.juni(2025))
        val revurdering = tac.opprettAutomatiskForlengelse(sak = sak, tiltaksdeltakelse = deltakelse, nåtilstand = forlenget)
        førBehandling(sak)
        tac.oppdaterTiltaksdeltakelse(sak.fnr, nåtilstand(forlenget))

        tac.behandleForlengelseAutomatisk(revurdering)

        return tac.hentRevurdering(sak, revurdering)
    }

    /**
     * Vedtaksbrevet for forlengelser forklarer forlengelsen og barn som fyller 16 år, så forlengelsen har ingen fritekst.
     * Barnetillegget er utledet av systemet, slik at brevet kan forklare barn som fyller 16 år.
     */
    private fun Revurdering.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode: Int, antallBarn: AntallBarn = AntallBarn.ZERO) {
        status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
        manueltBehandlesGrunner.shouldBeEmpty()
        fritekstTilVedtaksbrev.shouldBeNull()
        resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().harEndretBarnetillegg shouldBe false
        innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (6.mai(2025) til 30.juni(2025))
        this.antallDagerPerMeldeperiode.shouldNotBeNull().verdier.distinct() shouldBe listOf(AntallDagerForMeldeperiode(antallDagerPerMeldeperiode))
        barnetilleggsperioder.shouldNotBeNull().also {
            it.totalPeriode shouldBe (6.mai(2025) til 30.juni(2025))
            it.verdier.distinct() shouldBe listOf(antallBarn)
        }
    }

    @Test
    fun `deltakelsesmengden er endret til færre dager per uke - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.copy(antallDagerPerUke = 2.5F, deltakelseProsent = 50F) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE)
        }
    }

    @Test
    fun `kun prosenten er endret - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.copy(antallDagerPerUke = 5F, deltakelseProsent = 80F) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE)
        }
    }

    @Test
    fun `deltakelsesmengden var ikke oppgitt i vedtaket og er oppgitt nå - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                tidligereTilstand = { it.copy(antallDagerPerUke = null, deltakelseProsent = null) },
                nåtilstand = { it.copy(antallDagerPerUke = null, deltakelseProsent = 80F) },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE)
        }
    }

    @Test
    fun `deltakelsesmengden er ikke lenger oppgitt - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.copy(antallDagerPerUke = null, deltakelseProsent = null) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE)
        }
    }

    @Test
    fun `deltakelsesmengden er endret og bruker kan melde i helg - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.copy(antallDagerPerUke = 2F) }, kanSendeHelg = true)
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE)
        }
    }

    /**
     * Fulltid regnes som samme deltakelsesmengde uansett om den er oppgitt som dager per uke eller prosent.
     */
    @Test
    fun `fulltid er oppgitt som prosent i stedet for dager per uke - regnes som uendret og sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.copy(antallDagerPerUke = null, deltakelseProsent = 100F) })
                .skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
        }
    }

    /**
     * Antall dager per meldeperiode videreføres fra vedtaket, også når saksbehandler har satt et annet antall enn deltakelsesmengden tilsier.
     */
    @Test
    fun `uendret deltid - antall dager per meldeperiode videreføres fra vedtaket`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltid: (TiltaksdeltakelseIntern) -> TiltaksdeltakelseIntern = { it.copy(antallDagerPerUke = 3F, deltakelseProsent = 60F) }
            forlengOgBehandleAutomatisk(tac, tidligereTilstand = deltid, nåtilstand = deltid).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldBe
                    "Automatisk behandlet.\nTiltaksdeltakelsen er forlenget til 30. juni 2025."
            }
        }
    }

    @Test
    fun `startdatoen er endret - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.medPeriode(fraOgMed = 6.januar(2025)) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_STARTDATO)
        }
    }

    @Test
    fun `sluttdatoen er satt tilbake til siste innvilgede dag før behandlingen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.medPeriode(tilOgMed = 5.mai(2025)) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_SLUTTDATO_ER_IKKE_ETTER_INNVILGELSEN)
        }
    }

    @Test
    fun `sluttdatoen er fjernet før behandlingen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.medPeriode(tilOgMed = null) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_DELTAKELSEN_MANGLER_SLUTTDATO)
        }
    }

    @Test
    fun `deltakelsen er ikke aktuell før behandlingen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { it.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_DELTAKELSEN_HAR_UGYLDIG_STATUS)
        }
    }

    @Test
    fun `deltakelsen er borte fra registeret før behandlingen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, nåtilstand = { null })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_FANT_IKKE_TILTAKSDELTAKELSE)
        }
    }

    /**
     * Jobben oppretter ikke forlengelse når innvilgelsen sluttet før deltakelsen, men en omgjøring kan gjøre det mens forlengelsen venter.
     */
    @Test
    fun `innvilgelsen er omgjort til å slutte før deltakelsen før forlengelsen behandles - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, førBehandling = { sak -> omgjørInnvilgelsenTilOgMed(tac, sak, 30.april(2025)) })
                .skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_INNVILGELSEN_SLUTTER_FOR_DELTAKELSEN)
        }
    }

    /**
     * Omgjøringen innvilger til den forkortede sluttdatoen og opphører resten av vedtaksperioden.
     * Forlengelsen ville reversert opphøret av samme tiltak.
     */
    @Test
    fun `innvilgelsen er omgjort til forkortet deltakelse og resten opphørt før forlengelsen behandles - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                førBehandling = { sak ->
                    val deltakelse = sak.rammevedtaksliste.single().rammebehandling.saksopplysninger.tiltaksdeltakelser.single()
                    tac.oppdaterTiltaksdeltakelse(sak.fnr, deltakelse.medPeriode(tilOgMed = 30.april(2025)))
                    omgjørInnvilgelsenTilOgMed(tac, sak, 30.april(2025))
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_OVERLAPPER_ANDRE_VEDTAK)
        }
    }

    /** Omgjør søknadsbehandlingens vedtak slik at deltakelsen bare er innvilget til og med [tilOgMed], og resten av vedtaksperioden opphøres. */
    private suspend fun ApplicationTestBuilder.omgjørInnvilgelsenTilOgMed(tac: TestApplicationContextMedPostgres, sak: Sak, tilOgMed: LocalDate) {
        val vedtak = sak.rammevedtaksliste.single()
        val deltakelse = vedtak.rammebehandling.saksopplysninger.tiltaksdeltakelser.single()
        iverksettOmgjøringInnvilgelse(
            tac = tac,
            sakId = sak.id,
            rammevedtakIdSomOmgjøres = vedtak.id,
            innvilgelsesperioder = innvilgelsesperioder(deltakelse.periode.fraOgMed!! til tilOgMed, deltakelse),
        )
    }

    @Test
    fun `bruker har andre ytelser - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak ->
                    tac.leggTilYtelserFraUtbetaldata(
                        fnr = sak.fnr,
                        ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.juni(2025) til 30.juni(2025)))),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_ANDRE_YTELSER)
        }
    }

    @Test
    fun `bruker har fått lønnstilskudd i forlengelsen før behandlingen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                førBehandling = { sak ->
                    tac.leggTilTiltaksdeltakelseSomFratarRett(
                        fnr = sak.fnr,
                        deltakelse = testdeltakelse(
                            id = "TA7654321",
                            tiltakstype = Tiltakstype.SomFratarRett(tiltakskodeFraKilden = "MIDLONTIL"),
                            fraOgMed = 1.juni(2025),
                            tilOgMed = 30.juni(2025),
                        ) as Tiltaksdeltakelse.FratarRett,
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.SAKSOPPLYSNING_HAR_LONNSTILSKUDD)
        }
    }

    @Test
    fun `bruker har bare tiltakspenger fra utbetaldata - sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak ->
                    tac.leggTilYtelserFraUtbetaldata(
                        fnr = sak.fnr,
                        ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.TILTAKSPENGER, kildetekst = "Tiltakspenger", perioder = listOf(5.januar(2025) til 30.april(2025)))),
                    )
                },
            ).skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
        }
    }

    @Test
    fun `bruker har tiltakspengevedtak i Arena - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak ->
                    tac.leggTilTiltakspengevedtakFraArena(
                        fnr = sak.fnr,
                        vedtak = listOf(
                            ArenaTPVedtak(
                                fraOgMed = 1.juni(2025),
                                tilOgMed = 30.juni(2025),
                                rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
                                vedtakId = 1,
                            ),
                        ),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_VEDTAK_I_ARENA)
        }
    }

    @Test
    fun `bruker har tiltakspengevedtak i Arena uten sluttdato som startet før forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak ->
                    tac.leggTilTiltakspengevedtakFraArena(
                        fnr = sak.fnr,
                        vedtak = listOf(
                            ArenaTPVedtak(
                                fraOgMed = 1.april(2025),
                                tilOgMed = null,
                                rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
                                vedtakId = 1,
                            ),
                        ),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_VEDTAK_I_ARENA)
        }
    }

    @Test
    fun `bruker har løpende dagpenger som startet før forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak ->
                    tac.leggTilDagpengeperioder(
                        fnr = sak.fnr,
                        perioder = listOf(
                            Dagpengeperiode(
                                fraOgMed = 1.april(2025),
                                tilOgMed = null,
                                ytelsetype = Dagpengeperiode.Ytelsetype.PERMITTERING,
                                kilde = Dagpengeperiode.Kilde.DP_SAK,
                                harRett = true,
                            ),
                        ),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_DAGPENGER)
        }
    }

    /**
     * Forlengelsen innvilges fra og med 6. mai, så andre ytelser, vedtak i Arena og dagpenger sjekkes fra og med 5. april.
     */
    @Test
    fun `bruker har andre ytelser, tiltakspengevedtak i Arena og dagpenger inntil 31 dager før forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak -> sak.leggTilAndreYtelserArenavedtakOgDagpenger(tac, tilOgMed = 5.april(2025)) },
            ).skalVæreOverlattTilSaksbehandler(
                ManueltBehandlesGrunn.FORLENGELSE_ANDRE_YTELSER,
                ManueltBehandlesGrunn.FORLENGELSE_VEDTAK_I_ARENA,
                ManueltBehandlesGrunn.FORLENGELSE_DAGPENGER,
            )
        }
    }

    @Test
    fun `bruker har andre ytelser, tiltakspengevedtak i Arena og dagpenger mer enn 31 dager før forlengelsen - sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak -> sak.leggTilAndreYtelserArenavedtakOgDagpenger(tac, tilOgMed = 4.april(2025)) },
            ).skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
        }
    }

    private fun Sak.leggTilAndreYtelserArenavedtakOgDagpenger(tac: TestApplicationContextMedPostgres, tilOgMed: LocalDate) {
        tac.leggTilDagpengeperioder(
            fnr = fnr,
            perioder = listOf(
                Dagpengeperiode(
                    fraOgMed = 1.mars(2025),
                    tilOgMed = tilOgMed,
                    ytelsetype = Dagpengeperiode.Ytelsetype.ORDINÆRE_DAGPENGER,
                    kilde = Dagpengeperiode.Kilde.ARENA,
                    harRett = true,
                ),
            ),
        )
        tac.leggTilYtelserFraUtbetaldata(
            fnr = fnr,
            ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.mars(2025) til tilOgMed))),
        )
        tac.leggTilTiltakspengevedtakFraArena(
            fnr = fnr,
            vedtak = listOf(
                ArenaTPVedtak(
                    fraOgMed = 1.mars(2025),
                    tilOgMed = tilOgMed,
                    rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
                    vedtakId = 1,
                ),
            ),
        )
    }

    /**
     * Grunnene som kan vurderes uavhengig av hverandre, samles, slik at saksbehandler ser alt som hindret automatisk behandling.
     */
    @Test
    fun `flere grunner til manuell behandling - overlates til saksbehandler med alle grunnene`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                nåtilstand = {
                    it.medPeriode(fraOgMed = 6.januar(2025)).copy(
                        deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell,
                        antallDagerPerUke = 2.5F,
                        deltakelseProsent = 50F,
                    )
                },
                etterInnvilgelse = { sak ->
                    tac.leggTilYtelserFraUtbetaldata(
                        fnr = sak.fnr,
                        ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.juni(2025) til 30.juni(2025)))),
                    )
                    tac.leggTilTiltakspengevedtakFraArena(
                        fnr = sak.fnr,
                        vedtak = listOf(
                            ArenaTPVedtak(
                                fraOgMed = 1.juni(2025),
                                tilOgMed = 30.juni(2025),
                                rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
                                vedtakId = 1,
                            ),
                        ),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(
                ManueltBehandlesGrunn.FORLENGELSE_DELTAKELSEN_HAR_UGYLDIG_STATUS,
                ManueltBehandlesGrunn.FORLENGELSE_ENDRET_STARTDATO,
                ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE,
                ManueltBehandlesGrunn.FORLENGELSE_ANDRE_YTELSER,
                ManueltBehandlesGrunn.FORLENGELSE_VEDTAK_I_ARENA,
            )
        }
    }

    /**
     * Uten innvilgelsesperiode hoppes sjekkene som bygger på den over, også andre ytelser, men grunnene som ikke bygger på den, tas fortsatt med.
     */
    @Test
    fun `innvilgelsen er omgjort til å slutte før deltakelsen og startdatoen er endret - overlates til saksbehandler med begge grunnene`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                nåtilstand = { it.medPeriode(fraOgMed = 6.januar(2025)) },
                etterInnvilgelse = { sak ->
                    tac.leggTilYtelserFraUtbetaldata(
                        fnr = sak.fnr,
                        ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.juni(2025) til 30.juni(2025)))),
                    )
                },
                førBehandling = { sak -> omgjørInnvilgelsenTilOgMed(tac, sak, 30.april(2025)) },
            ).skalVæreOverlattTilSaksbehandler(
                ManueltBehandlesGrunn.FORLENGELSE_INNVILGELSEN_SLUTTER_FOR_DELTAKELSEN,
                ManueltBehandlesGrunn.FORLENGELSE_ENDRET_STARTDATO,
            )
        }
    }

    /**
     * Et vedtak som overlapper forlengelsen før den opprettes, gir oppgave i stedet for forlengelse.
     * Her iverksettes vedtaket mens forlengelsen venter på automatisk behandling.
     */
    @Test
    fun `en annen deltakelse innvilges i forlengelsen før den behandles - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                førBehandling = { sak ->
                    val annenDeltakelse = tac.tiltaksdeltakelse(2.juni(2025) til 31.august(2025))
                    iverksettSøknadsbehandling(
                        tac = tac,
                        sakId = sak.id,
                        fnr = sak.fnr,
                        tiltaksdeltakelse = annenDeltakelse,
                        innvilgelsesperioder = innvilgelsesperioder(annenDeltakelse.lukketPeriode!!, annenDeltakelse),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(
                ManueltBehandlesGrunn.FORLENGELSE_OVERLAPPER_ANDRE_VEDTAK,
                ManueltBehandlesGrunn.FORLENGELSE_OVERLAPPENDE_TILTAK,
            )
        }
    }

    @Test
    fun `bruker har søkt for en annen deltakelse som overlapper forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                etterInnvilgelse = { sak ->
                    val annenDeltakelse = tac.tiltaksdeltakelse(2.juni(2025) til 31.august(2025))
                    iverksettSøknadsbehandling(
                        tac = tac,
                        sakId = sak.id,
                        fnr = sak.fnr,
                        resultat = SøknadsbehandlingsresultatType.AVSLAG,
                        tiltaksdeltakelse = annenDeltakelse,
                        innvilgelsesperioder = innvilgelsesperioder(annenDeltakelse.lukketPeriode!!, annenDeltakelse),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_OVERLAPPENDE_TILTAK)
        }
    }

    /**
     * Antall dager per meldeperiode er felles for deltakelsene i en periode.
     * Vi vet derfor ikke hvor mange av dagene som gjaldt deltakelsen som forlenges.
     */
    @Test
    fun `deltakelsen var innvilget sammen med en annen deltakelse - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val annenDeltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            iverksettSøknadsbehandling(
                tac = tac,
                sakId = sak.id,
                fnr = sak.fnr,
                tiltaksdeltakelse = annenDeltakelse,
                innvilgelsesperioder = innvilgelsesperioder(
                    ObjectMother.innvilgelsesperiode(
                        periode = deltakelse.lukketPeriode!!,
                        tiltaksdeltakelser = nonEmptyListOf(deltakelse, annenDeltakelse),
                        antallDagerPerMeldeperiode = AntallDagerForMeldeperiode(10),
                    ),
                ),
            )
            val forlenget = deltakelse.medPeriode(tilOgMed = 30.juni(2025))
            val revurdering = tac.opprettAutomatiskForlengelse(sak = sak, tiltaksdeltakelse = deltakelse, nåtilstand = forlenget)

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_FLERE_TILTAK_I_GJELDENDE_VEDTAK)
        }
    }

    @Test
    fun `bruker kan melde i helg med uendret deltakelsesmengde - fylles ut og sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, kanSendeHelg = true).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldNotContain "dager per meldeperiode"
            }
        }
    }

    @Test
    fun `vedtaket har barnetillegg for barna i søknaden - barnetillegget videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggUtenIdent(fødselsdato = 1.januar(2018))),
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(2))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn.map { barn -> barn.fødselsdato to barn.perioder } shouldBe listOf(
                    1.januar(2015) to null,
                    1.januar(2018) to null,
                )
                it.barnetillegg.shouldNotBeNull().begrunnelse.shouldNotBeNull().verdi shouldBe
                    "Barnetillegg for 2 barn videreføres fra det gjeldende vedtaket."
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldNotContain "arnetillegg"
            }
        }
    }

    @Test
    fun `eldre vedtak har barnetillegg for like mange barn som søknaden - antall barn utledes fra søknaden og videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggUtenIdent(fødselsdato = 1.januar(2018))),
                antallBarnIVedtaketV1 = AntallBarn(2),
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(2))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV1>()
                it.barnetillegg.shouldNotBeNull().begrunnelse.shouldNotBeNull().verdi shouldBe
                    "Barnetillegg for 2 barn videreføres fra det gjeldende vedtaket."
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldNotContain "arnetillegg"
            }
        }
    }

    @Test
    fun `et barn fyller 16 i forlengelsen - barnetillegget reduseres fra 16-årsdagen`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 1.juni(2009))),
            ).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.manueltBehandlesGrunner.shouldBeEmpty()
                it.barnetilleggsperioder.shouldNotBeNull().perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallBarn(2), 6.mai(2025) til 31.mai(2025)),
                    PeriodeMedVerdi(AntallBarn(1), 1.juni(2025) til 30.juni(2025)),
                )
                it.barnetillegg.shouldNotBeNull().begrunnelse.shouldNotBeNull().verdi shouldBe
                    "Barnetillegget for 2 barn i det gjeldende vedtaket reduseres når barn fyller 16 år:\n" +
                    "2 barn fra og med 6. mai 2025 til og med 31. mai 2025.\n" +
                    "1 barn fra og med 1. juni 2025 til og med 30. juni 2025."
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldNotContain "arnetillegg"
                it.fritekstTilVedtaksbrev.shouldBeNull()
                tac.barnSomFyller16(it) shouldBe BarnSomFyller16(antall = 1, antallBarnIVedtaket = 2, sisteDagMedBarnetillegg = 30.juni(2025))
            }
        }
    }

    @Test
    fun `to av tre barn fyller 16 i forlengelsen - brevet skal forklare at barnetillegget stopper for begge`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(
                    barnetilleggMedIdent(fødselsdato = 1.januar(2015)),
                    barnetilleggMedIdent(fødselsdato = 1.juni(2009)),
                    barnetilleggMedIdent(fødselsdato = 15.juni(2009)),
                ),
            ).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.barnetilleggsperioder.shouldNotBeNull().perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallBarn(3), 6.mai(2025) til 31.mai(2025)),
                    PeriodeMedVerdi(AntallBarn(2), 1.juni(2025) til 14.juni(2025)),
                    PeriodeMedVerdi(AntallBarn(1), 15.juni(2025) til 30.juni(2025)),
                )
                it.fritekstTilVedtaksbrev.shouldBeNull()
                tac.barnSomFyller16(it) shouldBe BarnSomFyller16(antall = 2, antallBarnIVedtaket = 3, sisteDagMedBarnetillegg = 30.juni(2025))
            }
        }
    }

    @Test
    fun `det eneste barnet fyller 16 i forlengelsen - brevet skal oppgi siste dag med barnetillegg`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.juni(2009)))).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.barnetilleggsperioder.shouldNotBeNull().perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallBarn(1), 6.mai(2025) til 31.mai(2025)),
                    PeriodeMedVerdi(AntallBarn.ZERO, 1.juni(2025) til 30.juni(2025)),
                )
                it.fritekstTilVedtaksbrev.shouldBeNull()
                tac.barnSomFyller16(it) shouldBe BarnSomFyller16(antall = 1, antallBarnIVedtaket = 1, sisteDagMedBarnetillegg = 31.mai(2025))
            }
        }
    }

    @Test
    fun `forlengelse der et barn fyller 16 iverksettes - vedtaket får periodisert barnetillegg`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 1.juni(2009))),
                barnetilleggForSøknad = barnetilleggForBarnISøknaden(nonEmptyListOf(deltakelse.lukketPeriode!!)),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            tac.behandleForlengelseAutomatisk(revurdering)

            taRammebehandlinger(tac, listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter()).shouldNotBeNull()
            iverksettForBehandlingId(tac, sak.id, revurdering.id).shouldNotBeNull()

            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammevedtaksliste.also { vedtaksliste ->
                vedtaksliste.last().rammebehandling.id shouldBe revurdering.id
                vedtaksliste.last().rammebehandlingsresultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>()
                    .barnSomFyller16(vedtaksliste.first()) shouldBe
                    BarnSomFyller16(antall = 1, antallBarnIVedtaket = 2, sisteDagMedBarnetillegg = 30.juni(2025))
                vedtaksliste.barnetilleggsperioder.perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallBarn(2), 5.januar(2025) til 31.mai(2025)),
                    PeriodeMedVerdi(AntallBarn(1), 1.juni(2025) til 30.juni(2025)),
                )
                vedtaksliste.antallDagerPerMeldeperiode.perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallDagerForMeldeperiode(10), 5.januar(2025) til 30.juni(2025)),
                )
            }
        }
    }

    @Test
    fun `det eneste barnet fyller 16 dagen etter vedtaket - forlengelsen får ikke barnetillegg`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(tac, barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 6.mai(2009)))).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn.ZERO)
                it.barnetillegg.shouldNotBeNull().begrunnelse.shouldBeNull()
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldBe
                    "Automatisk behandlet.\n" +
                    "Tiltaksdeltakelsen er forlenget til 30. juni 2025.\n" +
                    "Barnetillegget for 1 barn i det gjeldende vedtaket faller bort, fordi barna har fylt 16 år."
                tac.barnSomFyller16(it) shouldBe BarnSomFyller16(antall = 1, antallBarnIVedtaket = 1, sisteDagMedBarnetillegg = 5.mai(2025))
            }
        }
    }

    @Test
    fun `vedtaket har ikke barnetillegg selv om søknaden har barn - forlengelsen får ikke barnetillegg`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                velgBarn = { false },
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn.ZERO)
                it.begrunnelseVilkårsvurdering.shouldNotBeNull().verdi shouldNotContain "arnetillegg"
                it.barnetillegg.shouldNotBeNull().begrunnelse.shouldBeNull()
                tac.barnSomFyller16(it).shouldBeNull()
            }
        }
    }

    @Test
    fun `eldre vedtak har barnetillegg for flere barn enn søknaden - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                antallBarnIVedtaketV1 = AntallBarn(2),
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG)
        }
    }

    @Test
    fun `eldre vedtak har barnetillegg for et barn utenfor EØS - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015), oppholderSegIEØS = Søknad.JaNeiSpm.Nei)),
                antallBarnIVedtaketV1 = AntallBarn(1),
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG)
        }
    }

    @Test
    fun `vedtaket har barnetillegg for et barn utenfor EØS - barnetillegget videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015), oppholderSegIEØS = Søknad.JaNeiSpm.Nei)),
            ).skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(1))
        }
    }

    @Test
    fun `vedtaket har barnetillegg for et barn saksbehandler har lagt til - barnetillegget videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                andreBarn = listOf(barnMedBarnetillegg(fornavn = "Kari", fødselsdato = 1.januar(2018))),
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(2))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn.single { barn -> barn.fornavn == "Kari" }
                    .kilde shouldBe BarnMedBarnetillegg.Kilde.Saksbehandler
            }
        }
    }

    @Test
    fun `et barn har barnetillegg i en kortere periode enn vedtaket - videreføres ikke`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                andreBarn = listOf(barnMedBarnetillegg(fornavn = "Kari", fødselsdato = 1.januar(2018), perioder = listOf(5.januar(2025) til 30.april(2025)))),
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(1))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn.map { barn -> barn.fødselsdato } shouldBe listOf(1.januar(2015))
                it.barnetillegg.shouldNotBeNull().begrunnelse.shouldNotBeNull().verdi shouldBe
                    "Barnetillegg for 1 barn videreføres fra det gjeldende vedtaket."
            }
        }
    }

    @Test
    fun `vedtaket har barnetillegg for ett av to barn i søknaden - bare det valgte barnet videreføres`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggUtenIdent(fødselsdato = 1.januar(2018))),
                velgBarn = { it.fødselsdato == 1.januar(2015) },
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(1))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn.single().also { barn ->
                    barn.fødselsdato shouldBe 1.januar(2015)
                    barn.kilde.shouldBeInstanceOf<BarnMedBarnetillegg.Kilde.Søknad>()
                    barn.perioder.shouldBeNull()
                }
            }
        }
    }

    @Test
    fun `et barn har en valgt periode som varer ut vedtaket - videreføres for hele forlengelsen`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                andreBarn = listOf(barnMedBarnetillegg(fornavn = "Kari", fødselsdato = 1.januar(2018), perioder = listOf(1.mars(2025) til 5.mai(2025)))),
            ).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(2))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn.single { barn -> barn.fornavn == "Kari" }.perioder.shouldBeNull()
            }
        }
    }

    /**
     * Barnet er valgt fra søknaden i søknadsbehandlingen og videreført i en revurdering, som er det gjeldende vedtaket ved forlengelsen.
     * Barnet beholder kilden fra søknaden gjennom hele kjeden, også når forlengelsen iverksettes og forlenges på nytt.
     */
    @Test
    fun `barnet fra søknaden videreføres gjennom revurdering, forlengelse og ny forlengelse`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak, søknad) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(5.januar(2025) til 31.mars(2025), deltakelse),
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015))),
                barnetilleggForSøknad = barnetilleggForBarnISøknaden(nonEmptyListOf(5.januar(2025) til 31.mars(2025))),
            )
            val barnet = søknad.barnetillegg.single().tilBarnMedBarnetillegg(søknad.id)
            iverksettRevurderingInnvilgelse(
                tac = tac,
                sakId = sak.id,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 5.mai(2025), deltakelse),
                barnetilleggRevurdering = barnetilleggV2(innvilgelsesperioder = nonEmptyListOf(1.april(2025) til 5.mai(2025)), barn = listOf(barnet)),
            )
            val forlenget = deltakelse.medPeriode(tilOgMed = 30.juni(2025))
            val forlengelse = tac.opprettAutomatiskForlengelse(sak = sak, tiltaksdeltakelse = deltakelse, nåtilstand = forlenget)

            tac.behandleForlengelseAutomatisk(forlengelse)

            tac.hentRevurdering(sak, forlengelse).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10, antallBarn = AntallBarn(1))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn shouldBe listOf(barnet)
            }
            taRammebehandlinger(tac, listOf(sak.id to forlengelse.id), saksbehandler = ObjectMother.beslutter()).shouldNotBeNull()
            iverksettForBehandlingId(tac, sak.id, forlengelse.id).shouldNotBeNull()

            val nyForlengelse = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = forlenget,
                nåtilstand = forlenget.medPeriode(tilOgMed = 31.august(2025)),
            )

            tac.behandleForlengelseAutomatisk(nyForlengelse)

            tac.hentRevurdering(sak, nyForlengelse).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (1.juli(2025) til 31.august(2025))
                it.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn shouldBe listOf(barnet)
            }
        }
    }

    @Test
    fun `søknaden har et barn som blir født i forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 1.juni(2025))),
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG)
        }
    }

    @Test
    fun `eldre vedtak og søknaden har et barn som blir født i forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 1.juni(2025))),
                antallBarnIVedtaketV1 = AntallBarn(1),
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG)
        }
    }

    @Test
    fun `søknaden har et barn som blir født samme dag som et annet fyller 16 år i forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(
                    barnetilleggMedIdent(fødselsdato = 1.januar(2015)),
                    barnetilleggMedIdent(fødselsdato = 1.juni(2009)),
                    barnetilleggMedIdent(fødselsdato = 1.juni(2025)),
                ),
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG)
        }
    }

    @Test
    fun `søknaden har et barn som blir født etter at et annet har fylt 16 år i forlengelsen - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(
                    barnetilleggMedIdent(fødselsdato = 1.januar(2015)),
                    barnetilleggMedIdent(fødselsdato = 1.juni(2009)),
                    barnetilleggMedIdent(fødselsdato = 2.juni(2025)),
                ),
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG)
        }
    }

    @Test
    fun `vedtaket er stanset før forlengelsen behandles - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            iverksettRevurderingStans(tac = tac, sakId = sak.id, stansFraOgMed = 2.mai(2025))

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_VEDTAKET_ER_STANSET_ELLER_OPPHORT)
        }
    }

    /**
     * Tiltak A er innvilget og stanset fra 1. mars, etter at deltakelsen ble avbrutt.
     * Tiltak B er innvilget i april, inne i stansperioden, og forlenges over resten av stansen.
     */
    @Test
    fun `stans av et annet tiltak hindrer ikke automatisk forlengelse - fylles ut og iverksettes`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelseA = tac.tiltaksdeltakelse(5.januar(2025) til 30.juni(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelseA,
                innvilgelsesperioder = innvilgelsesperioder(deltakelseA.lukketPeriode!!, deltakelseA),
            )
            val (_, stans) = iverksettRevurderingStans(tac = tac, sakId = sak.id, stansFraOgMed = 1.mars(2025))
            tac.oppdaterTiltaksdeltakelse(
                sak.fnr,
                deltakelseA.medPeriode(tilOgMed = 28.februar(2025)).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt),
            )
            val deltakelseB = tac.tiltaksdeltakelse(1.april(2025) til 30.april(2025))
            val (_, _, vedtakB) = iverksettSøknadsbehandling(
                tac = tac,
                sakId = sak.id,
                fnr = sak.fnr,
                tiltaksdeltakelse = deltakelseB,
                innvilgelsesperioder = innvilgelsesperioder(deltakelseB.lukketPeriode!!, deltakelseB),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelseB,
                nåtilstand = deltakelseB.medPeriode(tilOgMed = 30.juni(2025)),
            )

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.manueltBehandlesGrunner.shouldBeEmpty()
                it.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>().also { forlengelse ->
                    forlengelse.forlenger shouldBe ForlengerRammevedtak(rammevedtakId = vedtakB.id, forlengesFraOgMed = 1.mai(2025))
                    forlengelse.omgjørRammevedtak.rammevedtakIDer shouldBe listOf(stans.id)
                }
                it.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (1.mai(2025) til 30.juni(2025))
            }
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter()).shouldNotBeNull()
            iverksettForBehandlingId(tac, sak.id, revurdering.id).shouldNotBeNull()
        }
    }

    @Test
    fun `hele vedtaket er stanset før forlengelsen behandles - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            iverksettRevurderingStans(tac = tac, sakId = sak.id)

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_FANT_IKKE_GJELDENDE_VEDTAK)
        }
    }

    /**
     * Endringer som kommer før forlengelsen er behandlet, fanges opp når forlengelsen henter nå-tilstanden på nytt.
     * Etterpå sammenlignes de med forlengelsen, først som åpen behandling og så som gjeldende vedtak.
     * Ingen av dem skal gi nye revurderinger eller oppgaver.
     */
    @Test
    fun `flere forlengelser før og etter automatisk forlengelse gir verken ny revurdering eller oppgave`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            val forlengetIgjen = deltakelse.medPeriode(tilOgMed = 31.juli(2025))

            tac.behandleEndring(sak, deltakelse, forlengetIgjen).shouldBeInstanceOf<IngenRelevantEndring>()

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (6.mai(2025) til 31.juli(2025))
            }
            tac.behandleEndring(sak, deltakelse, forlengetIgjen).shouldBeInstanceOf<IngenRelevantEndring>()

            taRammebehandlinger(tac, listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter()).shouldNotBeNull()
            iverksettForBehandlingId(tac, sak.id, revurdering.id).shouldNotBeNull()

            tac.behandleEndring(sak, deltakelse, forlengetIgjen).shouldBeInstanceOf<IngenRelevantEndring>()

            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.map { it.id } shouldBe
                listOf(sak.rammebehandlinger.single().id, revurdering.id)
            tac.oppgaveKlient.shouldBeInstanceOf<OppgaveFakeKlient>().opprettedeOppgaverUtenDuplikatkontroll.shouldBeEmpty()
        }
    }

    /**
     * Meldekortet for meldeperioden der deltakelsen forlenges, er behandlet før forlengelsen.
     * Forlengelsen beregnes og simuleres derfor på nytt, uten at de utbetalte beløpene endres.
     * Dagene etter den tidligere sluttdatoen står fortsatt uten rett, til et nytt meldekort korrigerer dem.
     */
    @Test
    fun `meldekortet for meldeperioden som forlenges er behandlet - beregnes, simuleres og iverksettes`() {
        withTestApplicationContextAndPostgres(clock = TikkendeKlokke(fixedClockAt(1.mai(2025)))) { tac ->
            val deltakelse = tac.tiltaksdeltakelse(28.april(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            tac.clock.spolTil(12.mai(2025).atStartOfDay())
            val meldeperiode = sak.meldeperiodeKjeder.single().siste
            meldeperiode.periode shouldBe (28.april(2025) til 11.mai(2025))
            opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = meldeperiode.kjedeId,
                meldeperioder = listOf(
                    OppdatertMeldeperiodeDTO(
                        kjedeId = meldeperiode.kjedeId.verdi,
                        dager = meldeperiode.periode.tilDager().map {
                            OppdaterMeldekortdagDTO(
                                dato = it,
                                status = if (deltakelse.lukketPeriode!!.inneholder(it)) {
                                    MeldekortDagStatusDTO.DELTATT_UTEN_LØNN_I_TILTAKET
                                } else {
                                    MeldekortDagStatusDTO.IKKE_RETT_TIL_TILTAKSPENGER
                                },
                            )
                        },
                    ),
                ),
            ).shouldNotBeNull()

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).also {
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
                val utbetaling = it.utbetaling.shouldNotBeNull()
                utbetaling.simulering.shouldBeInstanceOf<Simulering.IngenEndring>()
                utbetaling.beregning.totalBeløp shouldBe 8 * 298
                utbetaling.beregning.beregninger.single().dager
                    .filter { dag -> dag.dato.isAfter(5.mai(2025)) }
                    .map { dag -> dag.beløp }.distinct() shouldBe listOf(0)
                it.utbetalingskontroll.shouldNotBeNull()
            }

            taRammebehandlinger(tac, listOf(sak.id to revurdering.id), saksbehandler = ObjectMother.beslutter()).shouldNotBeNull()
            iverksettForBehandlingId(tac, sak.id, revurdering.id).shouldNotBeNull()

            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammevedtaksliste.innvilgetTidslinje.totalPeriode shouldBe
                (28.april(2025) til 30.juni(2025))
        }
    }

    @Test
    fun `annen åpen behandling på saken - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            startRevurderingInnvilgelse(tac, sak.id)

            tac.behandleForlengelseAutomatisk(revurdering)

            tac.hentRevurdering(sak, revurdering).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.ANNET_APEN_BEHANDLING)
        }
    }

    @Test
    fun `annen åpen behandling og endret startdato - overlates til saksbehandler med begge grunnene`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                nåtilstand = { it.medPeriode(fraOgMed = 6.januar(2025)) },
                førBehandling = { sak -> startRevurderingInnvilgelse(tac, sak.id) },
            ).skalVæreOverlattTilSaksbehandler(
                ManueltBehandlesGrunn.ANNET_APEN_BEHANDLING,
                ManueltBehandlesGrunn.FORLENGELSE_ENDRET_STARTDATO,
            )
        }
    }

    /**
     * Forlengelsen starter 1. august, og klokka står 1. mai, altså tre måneder før.
     */
    @Test
    fun `forlengelsen starter langt frem i tid - behandles med en gang uten å settes på vent`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 31.juli(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 31.august(2025)),
            )

            tac.behandlingContext.delautomatiskRevurderingJobb.automatiskBehandleRevurdering(revurdering.id)

            tac.hentRevurdering(sak, revurdering).also {
                it.ventestatus.ventestatusHendelser.shouldBeEmpty()
                it.venterTil.shouldBeNull()
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (1.august(2025) til 31.august(2025))
            }
        }
    }

    /**
     * Forlengelser som lå på vent før de sluttet å settes på vent, er tatt av vent av en migrering, men har fortsatt ventestatusen.
     * Det samme gjelder om saksbehandler har satt forlengelsen på vent.
     * Jobben gjenopptar forlengelsen og behandler den, slik at gjenopptakelsen kommer med i ventestatusen og statistikken.
     */
    @Test
    fun `forlengelsen er satt på vent - gjenopptas og sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val revurdering = tac.opprettAutomatiskForlengelse(
                sak = sak,
                tiltaksdeltakelse = deltakelse,
                nåtilstand = deltakelse.medPeriode(tilOgMed = 30.juni(2025)),
            )
            settRammebehandlingPåVent(tac, sak.id, revurdering.id).shouldNotBeNull()
            tac.hentRevurdering(sak, revurdering).ventestatus.erSattPåVent shouldBe true

            tac.behandlingContext.delautomatiskRevurderingJobb.automatiskBehandleRevurdering(revurdering.id)

            tac.hentRevurdering(sak, revurdering).also {
                it.ventestatus.erSattPåVent shouldBe false
                it.ventestatus.ventestatusHendelser.last().endretAv shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.venterTil.shouldBeNull()
                it.skalVæreSendtTilBeslutningMed(antallDagerPerMeldeperiode = 10)
            }
            tac.sessionFactory.hentSaksstatistikk(sak.id)
                .filter { it.behandlingId == revurdering.id.toString() }
                .map { it.hendelse } shouldBe listOf(
                StatistikkhendelseType.OPPRETTET_REVURDERING.value,
                StatistikkhendelseType.BEHANDLING_SATT_PA_VENT.value,
                StatistikkhendelseType.BEHANDLING_GJENOPPTATT.value,
                StatistikkhendelseType.SENDT_TIL_BESLUTTER.value,
            )
        }
    }

    /**
     * Automatiske forlengelser ble tidligere opprettet som revurderinger til innvilgelse.
     * De som fortsatt er under automatisk behandling, fylles ut som innvilgelser med fritekst til vedtaksbrevet, slik som før.
     */
    @Test
    fun `automatisk forlengelse opprettet som revurdering til innvilgelse - fylles ut som innvilgelse og sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                barnFraSøknad = listOf(barnetilleggMedIdent(fødselsdato = 1.januar(2015)), barnetilleggMedIdent(fødselsdato = 1.juni(2009))),
                førBehandling = { sak -> tac.lagreSomRevurderingTilInnvilgelse(sak) },
            ).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.manueltBehandlesGrunner.shouldBeEmpty()
                it.resultat.shouldBeInstanceOf<Revurderingsresultat.Innvilgelse>()
                it.innvilgelsesperioder.shouldNotBeNull().totalPeriode shouldBe (6.mai(2025) til 30.juni(2025))
                it.barnetilleggsperioder.shouldNotBeNull().perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallBarn(2), 6.mai(2025) til 31.mai(2025)),
                    PeriodeMedVerdi(AntallBarn(1), 1.juni(2025) til 30.juni(2025)),
                )
                it.fritekstTilVedtaksbrev.shouldNotBeNull().verdi shouldBe
                    "Tiltaket ditt er forlenget. Vi forlenger derfor vedtaket ditt om tiltakspenger og barnetillegg.\n\n" +
                    "Barnetillegg gis for hvert barn under 16 år. " +
                    "Ett av dine barn fyller 16 år i tiltaksperioden. " +
                    "Barnetillegget for dette barnet vil derfor stoppe fra den dagen barnet ditt fyller 16 år. " +
                    "Vi viser til forskriften om tiltakspenger § 3."
            }
        }
    }

    /**
     * Forlengelsen ble opprettet for vedtaket fra søknaden, men en revurdering har innvilget frem til den forrige sluttdatoen før forlengelsen behandles.
     * Deltakelsen er deretter forlenget på nytt, så systemet kan utlede en forlengelse, men fra dagen etter revurderingen og ikke fra dagen etter vedtaket som forlenges.
     */
    @Test
    fun `et nytt vedtak er iverksatt etter at forlengelsen ble opprettet - overlates til saksbehandler`() {
        withTestApplicationContextAndPostgres { tac ->
            forlengOgBehandleAutomatisk(
                tac,
                nåtilstand = { it.medPeriode(tilOgMed = 31.juli(2025)) },
                førBehandling = { sak ->
                    val forlenget = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last()
                        .saksopplysninger.tiltaksdeltakelser.single()
                    forlenget.periode.tilOgMed shouldBe 30.juni(2025)
                    iverksettRevurderingInnvilgelse(
                        tac = tac,
                        sakId = sak.id,
                        innvilgelsesperioder = innvilgelsesperioder(6.mai(2025) til 30.juni(2025), forlenget),
                    )
                },
            ).skalVæreOverlattTilSaksbehandler(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_FYLLES_UT)
        }
    }

    @Test
    fun `manuelt opprettet innvilgelse - behandles ikke automatisk`() {
        withTestApplicationContextAndPostgres { tac ->
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            val (_, revurdering) = startRevurderingInnvilgelse(tac, sak.id)

            tac.behandlingContext.delautomatiskRevurderingJobb.automatiskBehandleRevurdering(revurdering.id)

            tac.hentRevurdering(sak, revurdering) shouldBe revurdering
        }
    }
}
