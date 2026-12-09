package no.nav.tiltakspenger.saksbehandling.utbetaling.service

import arrow.core.left
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedInMemoryDb
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KanIkkeMigrereTilOppdragsversjon3
import org.junit.jupiter.api.Test

class MigrerTilOppdragsversjon3ServiceTest {

    @Test
    fun `avviser migrering i prod uten å røre saken`() {
        val tac = TestApplicationContextMedInMemoryDb()
        val ubruktSessionFactory = object : SessionFactory {
            override fun <T> withSessionContext(disableSessionCounter: Boolean, action: (SessionContext) -> T): T =
                error("Skal ikke bruke sesjon")

            override fun <T> withSessionContext(
                sessionContext: SessionContext?,
                disableSessionCounter: Boolean,
                action: (SessionContext) -> T,
            ): T = error("Skal ikke bruke sesjon")

            override fun <T> withTransactionContext(disableSessionCounter: Boolean, action: (TransactionContext) -> T): T =
                error("Skal ikke bruke transaksjon")

            override fun <T> withTransactionContext(
                transactionContext: TransactionContext?,
                disableSessionCounter: Boolean,
                action: (TransactionContext) -> T,
            ): T = error("Skal ikke bruke transaksjon")

            override fun <T> use(
                transactionContext: TransactionContext,
                disableSessionCounter: Boolean,
                action: (TransactionContext) -> T,
            ): T = error("Skal ikke bruke transaksjon")
        }
        val service = MigrerTilOppdragsversjon3Service(
            sakRepo = tac.sakContext.sakRepo,
            utbetalingRepo = tac.utbetalingContext.utbetalingRepo,
            utbetalingsklient = tac.utbetalingFakeKlient,
            v3Simuleringsklient = tac.utbetalingFakeKlient,
            clock = fixedClock,
            sessionFactory = ubruktSessionFactory,
            erProd = true,
        )
        runTest {
            service.migrer(SakId.random()) shouldBe KanIkkeMigrereTilOppdragsversjon3.FunksjonenErIkkePåslått.left()
        }
    }
}
