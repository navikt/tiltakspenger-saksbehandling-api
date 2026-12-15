package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.persistering.infra.sqlQuery
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetillegg
import no.nav.tiltakspenger.saksbehandling.routes.JobberEtterIverksettelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettOmgjøringInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgIverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingId
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.VedtattUtbetaling
import org.junit.jupiter.api.Test

/**
 * Verifiserer at en beregning som er endret i databasen etter vedtaket stopper utbetalingen, også når totalbeløpet er uendret, og at den sendes når beregningen er rettet.
 */
class SendUtbetalingerJobbKontrollberegningTest {

    @Test
    @IsolatedDatabaseTest
    fun `meldekortutbetaling med endret beregning i databasen sendes ikke`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac, jobber = JobberEtterIverksettelse.ingen)
            val (_, vedtak) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                jobber = JobberEtterIverksettelse.ingen,
            )!!

            tac.verifiserStoppetVedEndretBeregning(
                utbetaling = vedtak.utbetaling,
                tabell = "meldekortbehandling",
                kolonne = "beregninger",
                behandlingId = vedtak.meldekortId.toString(),
            )
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `utbetaling fra rammebehandling med endret beregning i databasen sendes ikke`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, søknadsvedtak) = iverksettSøknadsbehandling(tac = tac)
            opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
            )!!
            val (_, omgjøringsvedtak) = iverksettOmgjøringInnvilgelse(
                tac = tac,
                sakId = sak.id,
                rammevedtakIdSomOmgjøres = søknadsvedtak.id,
                barnetilleggRevurdering = barnetillegg(periode = søknadsvedtak.periode, antallBarn = AntallBarn(2)),
                jobber = JobberEtterIverksettelse.ingen,
            )

            tac.verifiserStoppetVedEndretBeregning(
                utbetaling = omgjøringsvedtak.utbetaling.shouldNotBeNull(),
                tabell = "behandling",
                kolonne = "beregning",
                behandlingId = omgjøringsvedtak.behandlingId.toString(),
            )
        }
    }

    /**
     * Flytter én krone mellom to dager i den lagrede beregningen, slik at totalbeløpet er uendret, og kjører jobben.
     * Deretter settes den opprinnelige beregningen tilbake, og jobben kjøres på nytt.
     */
    private suspend fun TestApplicationContextMedPostgres.verifiserStoppetVedEndretBeregning(
        utbetaling: VedtattUtbetaling,
        tabell: String,
        kolonne: String,
        behandlingId: String,
    ) {
        val opprinnelig = hentBeregningJson(tabell, kolonne, behandlingId)
        val (første, andre) = Regex(""""beløp":\s*([1-9]\d*)""").findAll(opprinnelig).take(2).toList()
        val endret = opprinnelig
            .replaceRange(andre.range, """"beløp": ${andre.groupValues[1].toInt() - 1}""")
            .replaceRange(første.range, """"beløp": ${første.groupValues[1].toInt() + 1}""")
        lagreBeregningJson(tabell, kolonne, behandlingId, endret)
        hentUtbetaling(utbetaling.id).totalBeløp shouldBe utbetaling.totalBeløp

        utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        hentUtbetaling(utbetaling.id).sendtTilUtbetaling.shouldBeNull()

        lagreBeregningJson(tabell, kolonne, behandlingId, opprinnelig)

        utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()

        hentUtbetaling(utbetaling.id).sendtTilUtbetaling.shouldNotBeNull()
    }

    private fun TestApplicationContextMedPostgres.hentBeregningJson(
        tabell: String,
        kolonne: String,
        behandlingId: String,
    ): String = sessionFactory.withSession { session ->
        session.run(
            sqlQuery(
                "select $kolonne from $tabell where id = :id",
                "id" to behandlingId,
            ).map { it.string(kolonne) }.asSingle,
        )!!
    }

    private fun TestApplicationContextMedPostgres.lagreBeregningJson(
        tabell: String,
        kolonne: String,
        behandlingId: String,
        json: String,
    ) {
        sessionFactory.withSession { session ->
            session.run(
                sqlQuery(
                    "update $tabell set $kolonne = :json::jsonb where id = :id",
                    "id" to behandlingId,
                    "json" to json,
                ).asUpdate,
            ) shouldBe 1
        }
    }

    private fun TestApplicationContextMedPostgres.hentUtbetaling(utbetalingId: UtbetalingId): VedtattUtbetaling =
        sessionFactory.withTransactionContext { tx ->
            utbetalingContext.utbetalingRepo.hent(utbetalingId, tx)!!
        }
}
