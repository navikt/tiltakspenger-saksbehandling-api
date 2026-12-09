package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb

import arrow.core.Either
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedInMemoryDb
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.infra.metrikker.Utbetalingsmålinger
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingDetSkalHentesStatusFor
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingId
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalingsklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalingsstatus
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.UtbetalingFakeRepo
import org.junit.jupiter.api.Test

class OppdaterUtbetalingsstatusJobbTest {
    @Test
    fun `innhenting av status som ikke har fått ok etter mange forsøkblir forsøkt på nytt etter en stund`() = runTest {
        val forventetUtbetaling = ObjectMother.utbetalingDetSkalHentesStatusFor(
            forsøkshistorikk = Forsøkshistorikk.opprett(
                antallForsøk = 10,
                forrigeForsøk = nå(fixedClock).minusHours(25),
                clock = fixedClock,
            ),
        )
        var antallHentStatusKall = 0
        val oppdaterteStatuser = mutableListOf<Pair<UtbetalingId, Utbetalingsstatus>>()
        val utbetalingRepo = object : UtbetalingRepo by UtbetalingFakeRepo() {
            override fun hentDeSomSkalHentesUtbetalingsstatusFor(limit: Int): List<UtbetalingDetSkalHentesStatusFor> =
                listOf(forventetUtbetaling)

            override fun oppdaterUtbetalingsstatus(
                utbetalingId: UtbetalingId,
                status: Utbetalingsstatus,
                metadata: Forsøkshistorikk,
                context: TransactionContext?,
            ) {
                oppdaterteStatuser.add(utbetalingId to status)
            }
        }
        val tac = TestApplicationContextMedInMemoryDb()
        val utbetalingsklient = object : Utbetalingsklient by tac.utbetalingFakeKlient {
            override suspend fun hentUtbetalingsstatus(
                utbetaling: UtbetalingDetSkalHentesStatusFor,
            ): Either<HttpKlientError, Utbetalingsstatus> {
                utbetaling shouldBe forventetUtbetaling
                antallHentStatusKall++
                return Either.Right(Utbetalingsstatus.Ok)
            }
        }
        val sendUtbetalingerJobb =
            OppdaterUtbetalingsstatusJobb(utbetalingRepo, utbetalingsklient, fixedClock, Utbetalingsmålinger(SimpleMeterRegistry()))

        sendUtbetalingerJobb.oppdaterUtbetalingsstatus()

        antallHentStatusKall shouldBe 1
        oppdaterteStatuser shouldBe listOf(forventetUtbetaling.utbetalingId to Utbetalingsstatus.Ok)
    }
}
