package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb

import arrow.core.Either
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.libs.persistering.test.common.TestSessionFactory
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeRettTilTiltakspenger
import no.nav.tiltakspenger.saksbehandling.infra.metrikker.Utbetalingsmålinger
import no.nav.tiltakspenger.saksbehandling.infra.setup.MdcKorrelasjon
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelse
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkDTO
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeUtbetale
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.MeldekortvedtakRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsmigrering
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragstilstand
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SendtUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingId
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalingsklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.VedtattUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.toUtbetalingRequestDTO
import org.junit.jupiter.api.Test

class SendUtbetalingerJobbTest {
    private class Oppsett {
        val tx = TestSessionFactory.transactionContext
        val utbetalingRepo = mockk<UtbetalingRepo>()
        val utbetalingsklient = mockk<Utbetalingsklient>()
        val utbetalingProducer = mockk<UtbetalingProducer>()
        val statistikkService = mockk<StatistikkService>()
        val statistikk = mockk<StatistikkDTO>()
        val sakRepo = mockk<SakRepo>()
        val meldekortvedtakRepo = mockk<MeldekortvedtakRepo>()
        val sak: Sak
        val meldekortvedtak: Meldekortvedtak
        val utbetaling: VedtattUtbetaling

        init {
            sakMedMeldekortutbetaling().also { (sak, meldekortvedtak) ->
                this.sak = sak
                this.meldekortvedtak = meldekortvedtak
                this.utbetaling = meldekortvedtak.utbetaling
            }
        }

        val målinger = Utbetalingsmålinger(SimpleMeterRegistry())

        val sendUtbetalingerJobb = SendUtbetalingerJobb(
            utbetalingRepo = utbetalingRepo,
            sakRepo = sakRepo,
            meldekortvedtakRepo = meldekortvedtakRepo,
            utbetalingsklient = utbetalingsklient,
            utbetalingProducer = utbetalingProducer,
            statistikkService = statistikkService,
            sessionFactory = TestSessionFactory(),
            clock = fixedClock,
            korrelasjon = MdcKorrelasjon(),
            målinger = målinger,
        )

        init {
            every { sakRepo.hentForSakId(sak.id) } returns sak
            every { meldekortvedtakRepo.hentForVedtakId(meldekortvedtak.id) } returns meldekortvedtak
            every { utbetalingRepo.hentForUtsjekk() } returns listOf(utbetaling)
            every { utbetalingRepo.hentOppdragsversjon(utbetaling.sakId) } returns Oppdragsversjon.V2
            every { utbetalingRepo.låsOppdragstilstand(utbetaling.sakId, any()) } returns Oppdragstilstand(Oppdragsversjon.V2, null)
            coEvery { statistikkService.generer(*anyVararg<Statistikkhendelse>()) } returns statistikk
            justRun { statistikkService.lagre(statistikk, tx) }
            justRun { utbetalingRepo.markerSendtTilUtbetaling(utbetaling.id, any(), tx) }
        }
    }

    @Test
    fun `statistikk og markering som sendt skrives i transaksjonen før kallet til helved`() = runTest {
        val oppsett = Oppsett()
        val sendtUtbetaling = SendtUtbetaling("req", "res", 202, alleredeMottattTidligere = false)
        coEvery { oppsett.utbetalingsklient.iverksett(any(), any()) } returns Either.Right(sendtUtbetaling)
        justRun { oppsett.utbetalingRepo.lagreUtbetalingsrespons(oppsett.utbetaling.id, sendtUtbetaling, oppsett.tx) }

        oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        coVerifyOrder {
            oppsett.statistikkService.lagre(oppsett.statistikk, oppsett.tx)
            oppsett.utbetalingRepo.markerSendtTilUtbetaling(oppsett.utbetaling.id, any(), oppsett.tx)
            oppsett.utbetalingsklient.iverksett(oppsett.utbetaling.toUtbetalingRequestDTO(null), any())
            oppsett.utbetalingRepo.lagreUtbetalingsrespons(oppsett.utbetaling.id, sendtUtbetaling, oppsett.tx)
        }
        oppsett.målinger.kontrollberegningFeilet.count() shouldBe 0.0
    }

    @Test
    fun `feilrespons fra helved lagres utenfor transaksjonen som rulles tilbake`() = runTest {
        val oppsett = Oppsett()
        val kunneIkkeUtbetale = KunneIkkeUtbetale(request = "req", feil = ObjectMother.httpKlientUventetStatus(statusCode = 409, body = "res"))
        coEvery { oppsett.utbetalingsklient.iverksett(any(), any()) } returns Either.Left(kunneIkkeUtbetale)
        justRun { oppsett.utbetalingRepo.lagreUtbetalingsrespons(oppsett.utbetaling.id, kunneIkkeUtbetale, null) }

        oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        verify(exactly = 1) { oppsett.utbetalingRepo.lagreUtbetalingsrespons(oppsett.utbetaling.id, kunneIkkeUtbetale, null) }
    }

    @Test
    fun `sak som er sperret eller migrert etter utvalget sendes ikke`() {
        runTest {
            val oppsett = Oppsett()
            every { oppsett.utbetalingRepo.låsOppdragstilstand(oppsett.utbetaling.sakId, any()) } returnsMany listOf(
                Oppdragstilstand(Oppdragsversjon.V2, Oppdragsmigrering.SPERRET),
                Oppdragstilstand(Oppdragsversjon.V3, Oppdragsmigrering.FERDIG),
                Oppdragstilstand(Oppdragsversjon.V2, null),
            )

            oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

            oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

            verify(exactly = 0) { oppsett.statistikkService.lagre(oppsett.statistikk, oppsett.tx) }
            verify(exactly = 0) { oppsett.utbetalingRepo.markerSendtTilUtbetaling(any(), any(), any()) }
            coVerify(exactly = 0) { oppsett.utbetalingsklient.iverksett(any(), any()) }
        }
    }

    @Test
    fun `utbetaling sendes ikke når en meldeperiode kopiert fra forrige utbetaling er over maksbeløpet`() = runTest {
        val oppsett = Oppsett()
        val forrigeUtbetalingId = UtbetalingId.random()
        val utbetaling = oppsett.utbetaling.copy(forrigeUtbetalingId = forrigeUtbetalingId)
        val endretForrigeJson = ObjectMother.utbetaling(
            beregning = ObjectMother.lagBeregning(
                startDato = 5.januar(2026),
                barnetilleggsPerioder = SammenhengendePeriodisering(
                    PeriodeMedVerdi(AntallBarn(99), Periode(5.januar(2026), 18.januar(2026))),
                ),
            ),
        ).toUtbetalingRequestDTO(null)
        every { oppsett.utbetalingRepo.hentForUtsjekk() } returns listOf(utbetaling)
        every { oppsett.utbetalingRepo.hentUtbetalingJson(forrigeUtbetalingId) } returns endretForrigeJson

        oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        verify(exactly = 0) { oppsett.statistikkService.lagre(oppsett.statistikk, oppsett.tx) }
        verify(exactly = 0) { oppsett.utbetalingRepo.markerSendtTilUtbetaling(any(), any(), any()) }
        coVerify(exactly = 0) { oppsett.utbetalingsklient.iverksett(any(), any()) }
    }

    @Test
    fun `utbetaling sendes selv om linjene kopiert fra forrige utbetaling avviker fra kontrollberegningen av kjeden`() = runTest {
        val oppsett = Oppsett()
        val forrigeUtbetalingId = UtbetalingId.random()
        val utbetaling = oppsett.utbetaling.copy(forrigeUtbetalingId = forrigeUtbetalingId)
        val forrigeJsonUtenforKjeden = ObjectMother.utbetaling(beregning = ObjectMother.lagBeregning(startDato = 5.januar(2026)))
            .toUtbetalingRequestDTO(null)
        val sendtUtbetaling = SendtUtbetaling("req", "res", 202, alleredeMottattTidligere = false)
        every { oppsett.utbetalingRepo.hentForUtsjekk() } returns listOf(utbetaling)
        every { oppsett.utbetalingRepo.hentUtbetalingJson(forrigeUtbetalingId) } returns forrigeJsonUtenforKjeden
        coEvery { oppsett.utbetalingsklient.iverksett(any(), any()) } returns Either.Right(sendtUtbetaling)
        justRun { oppsett.utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, sendtUtbetaling, oppsett.tx) }

        oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        coVerify(exactly = 1) { oppsett.utbetalingsklient.iverksett(utbetaling.toUtbetalingRequestDTO(forrigeJsonUtenforKjeden), any()) }
        oppsett.målinger.kontrollberegningFeilet.count() shouldBe 1.0
    }

    @Test
    fun `utbetaling sendes selv om beregningen avviker fra kontrollberegningen`() = runTest {
        val oppsett = Oppsett()
        val beregning = oppsett.utbetaling.beregning
        val utbetaling = oppsett.utbetaling.copy(
            beregning = beregning.copy(
                beregninger = beregning.beregninger.map { meldeperiode ->
                    meldeperiode.copy(dager = meldeperiode.dager.map { dag -> if (dag.totalBeløp > 0) IkkeRettTilTiltakspenger(dag.dato) else dag })
                },
            ),
        )
        val sendtUtbetaling = SendtUtbetaling("req", "res", 202, alleredeMottattTidligere = false)
        every { oppsett.utbetalingRepo.hentForUtsjekk() } returns listOf(utbetaling)
        coEvery { oppsett.utbetalingsklient.iverksett(any(), any()) } returns Either.Right(sendtUtbetaling)
        justRun { oppsett.utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, sendtUtbetaling, oppsett.tx) }

        oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        coVerify(exactly = 1) { oppsett.utbetalingsklient.iverksett(utbetaling.toUtbetalingRequestDTO(null), any()) }
        // Requesten lages fra den endrede beregningen, så avviket fanges også av kontrollen av utbetalingslinjene.
        oppsett.målinger.kontrollberegningFeilet.count() shouldBe 2.0
    }

    @Test
    fun `utbetaling sendes selv om kontrollberegningen feiler`() = runTest {
        val oppsett = Oppsett()
        val sendtUtbetaling = SendtUtbetaling("req", "res", 202, alleredeMottattTidligere = false)
        every { oppsett.utbetalingRepo.hentForUtsjekk() } returns listOf(oppsett.utbetaling)
        every { oppsett.sakRepo.hentForSakId(oppsett.utbetaling.sakId) } returns mockk<Sak>()
        coEvery { oppsett.utbetalingsklient.iverksett(any(), any()) } returns Either.Right(sendtUtbetaling)
        justRun { oppsett.utbetalingRepo.lagreUtbetalingsrespons(oppsett.utbetaling.id, sendtUtbetaling, oppsett.tx) }

        oppsett.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        coVerify(exactly = 1) { oppsett.utbetalingsklient.iverksett(oppsett.utbetaling.toUtbetalingRequestDTO(null), any()) }
        oppsett.målinger.kontrollberegningFeilet.count() shouldBe 2.0
    }
}
