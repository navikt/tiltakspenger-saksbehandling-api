package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb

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
import no.nav.tiltakspenger.libs.persistering.test.common.TestSessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.infra.metrikker.Utbetalingsmålinger
import no.nav.tiltakspenger.saksbehandling.infra.setup.MdcKorrelasjon
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelse
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkDTO
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.MeldekortvedtakRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragstilstand
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ProdusertUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalingsklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.VedtattUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utsjekk.kontrakter.felles.Satstype
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.tilHelvedUtbetalingJson
import org.junit.jupiter.api.Test

class SendUtbetalingerJobbVersjon3Test {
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
            every { utbetalingRepo.hentOppdragsversjon(utbetaling.sakId) } returns Oppdragsversjon.V3
            every { utbetalingRepo.låsOppdragstilstand(utbetaling.sakId, any()) } returns Oppdragstilstand(Oppdragsversjon.V3, null)
            coEvery { statistikkService.generer(*anyVararg<Statistikkhendelse>()) } returns statistikk
            justRun { statistikkService.lagre(statistikk, tx) }
            justRun { utbetalingRepo.markerSendtTilUtbetaling(utbetaling.id, any(), tx) }
            every { utbetalingRepo.hentUtbetalingJson(utbetaling.id) } returns null
        }
    }

    @Test
    fun `sak på versjon 3 lagrer requesten før sending og produserer i sendetransaksjonen`() = runTest {
        with(Oppsett()) {
            val helvedUtbetalingJson = utbetaling.tilHelvedUtbetalingJson(null)
            every {
                utbetalingRepo.lagreUtbetalingJsonHvisMangler(utbetaling.id, any(), tx)
            } returns helvedUtbetalingJson
            justRun { utbetalingProducer.produser(utbetaling.id, any()) }
            justRun { utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, any(), tx) }

            sendUtbetalingerJobb.sendUtbetalingerTilHelved()

            coVerifyOrder {
                utbetalingRepo.lagreUtbetalingJsonHvisMangler(utbetaling.id, any(), tx)
                statistikkService.lagre(statistikk, tx)
                utbetalingRepo.markerSendtTilUtbetaling(utbetaling.id, any(), tx)
                utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, any(), tx)
                utbetalingProducer.produser(utbetaling.id, any())
            }
            coVerify(exactly = 0) { utbetalingsklient.iverksett(any(), any()) }
        }
    }

    @Test
    fun `eksisterende snapshot brukes uten å kjøre mapperen på nytt`() = runTest {
        with(Oppsett()) {
            val utbetalingSomIkkeKanMappes = utbetaling.copy(satstype = Satstype.MÅNEDLIG)
            // Mapperen feiler for månedlig satstype, så requesten må komme fra den lagrede strengen.
            val lagretRequest = utbetaling.tilHelvedUtbetalingJson(null)
            every { utbetalingRepo.hentForUtsjekk() } returns listOf(utbetalingSomIkkeKanMappes)
            every { utbetalingRepo.hentOppdragsversjon(utbetalingSomIkkeKanMappes.sakId) } returns Oppdragsversjon.V3
            every { utbetalingRepo.låsOppdragstilstand(utbetalingSomIkkeKanMappes.sakId, any()) } returns Oppdragstilstand(Oppdragsversjon.V3, null)
            every { utbetalingRepo.hentUtbetalingJson(utbetalingSomIkkeKanMappes.id) } returns lagretRequest
            justRun { utbetalingRepo.markerSendtTilUtbetaling(utbetalingSomIkkeKanMappes.id, any(), tx) }
            justRun {
                utbetalingRepo.lagreUtbetalingsrespons(
                    utbetalingSomIkkeKanMappes.id,
                    ProdusertUtbetaling(lagretRequest),
                    tx,
                )
            }
            justRun { utbetalingProducer.produser(utbetalingSomIkkeKanMappes.id, lagretRequest) }

            sendUtbetalingerJobb.sendUtbetalingerTilHelved()

            coVerifyOrder {
                utbetalingRepo.hentUtbetalingJson(utbetalingSomIkkeKanMappes.id)
                utbetalingRepo.lagreUtbetalingsrespons(
                    utbetalingSomIkkeKanMappes.id,
                    ProdusertUtbetaling(lagretRequest),
                    tx,
                )
                utbetalingProducer.produser(utbetalingSomIkkeKanMappes.id, lagretRequest)
            }
            verify(exactly = 0) {
                utbetalingRepo.lagreUtbetalingJsonHvisMangler(any(), any(), any())
            }
        }
    }

    @Test
    fun `manglende utbetaling ved lagring av snapshot produserer ikke på kafka`() = runTest {
        with(Oppsett()) {
            every {
                utbetalingRepo.lagreUtbetalingJsonHvisMangler(utbetaling.id, any(), tx)
            } returns null

            sendUtbetalingerJobb.sendUtbetalingerTilHelved()

            verify(exactly = 0) { utbetalingProducer.produser(any(), any()) }
            verify(exactly = 0) { statistikkService.lagre(statistikk, tx) }
        }
    }

    @Test
    fun `lagret request over maksbeløpet produseres ikke`() = runTest {
        with(Oppsett()) {
            val lagretRequest = utbetaling.tilHelvedUtbetalingJson(null)
                .replaceFirst(Regex(""""beløp":\d+"""), """"beløp":99999""")
            every { utbetalingRepo.hentUtbetalingJson(utbetaling.id) } returns lagretRequest

            sendUtbetalingerJobb.sendUtbetalingerTilHelved()

            verify(exactly = 0) { utbetalingRepo.markerSendtTilUtbetaling(any(), any(), any()) }
            verify(exactly = 0) { utbetalingProducer.produser(any(), any()) }
            målinger.kontrollberegningFeilet.count() shouldBe 1.0
        }
    }
}
