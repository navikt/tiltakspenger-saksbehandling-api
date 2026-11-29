package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.KanIkkeOppdatereMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.oppdaterMeldekort
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.service.SimulerService
import java.time.Clock

/**
 * Har ansvar for å ta imot et utfylt meldekort og lagre det.
 */
class OppdaterMeldekortbehandlingService(
    private val meldekortbehandlingRepo: MeldekortbehandlingRepo,
    private val sakService: SakService,
    private val simulerService: SimulerService,
    private val sessionFactory: SessionFactory,
) {
    private val logger = KotlinLogging.logger {}

    suspend fun oppdaterMeldekort(
        kommando: OppdaterMeldekortbehandlingKommando,
        clock: Clock,
    ): Either<KanIkkeOppdatereMeldekortbehandling, Pair<Sak, MeldekortUnderBehandling>> {
        val sak = sakService.hentForSakId(kommando.sakId)

        val (oppdatertSak, meldekort, simulering) = sak.oppdaterMeldekort(
            kommando = kommando,
            simuler = { behandling ->
                simulerService.simulerMeldekort(
                    behandling = behandling,
                    forrigeUtbetaling = sak.utbetalinger.lastOrNull(),
                    meldeperiodeKjeder = sak.meldeperiodeKjeder,
                    brukersNavkontor = { behandling.navkontor },
                    kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort,
                )
            },
            clock = clock,
        ).getOrElse {
            logger.warn { "Kan ikke oppdatere meldekortbehandling ${kommando.meldekortId}: $it. Saksbehandler: ${kommando.saksbehandler.navIdent}, correlationId: ${kommando.correlationId}" }
            return it.left()
        }

        // Oppdateringen kan utvide behandlingen med nye kjeder, og simuleringen gir et vindu der den automatiske behandlingen kan ta dem.
        val tatteKjeder = sessionFactory.withTransactionContext { tx ->
            meldekortbehandlingRepo.låsKjedeendringer(sak.id, tx)
            val lagrede = meldekortbehandlingRepo.hentForSakId(sak.id, tx) ?: Meldekortbehandlinger.empty()
            sak.meldekortbehandlinger.kjederTattAvAndreBehandlinger(
                lagrede = lagrede,
                kjedeIder = meldekort.kjedeIder,
                ekskluderBehandlingId = meldekort.id,
            ).also {
                if (it.isEmpty()) {
                    meldekortbehandlingRepo.oppdater(meldekort, simulering, tx)
                }
            }
        }
        if (tatteKjeder.isNotEmpty()) {
            logger.warn { "Kan ikke oppdatere meldekortbehandling ${meldekort.id}, siden kjedene $tatteKjeder ble tatt av en annen behandling samtidig. Saksbehandler: ${kommando.saksbehandler.navIdent}, correlationId: ${kommando.correlationId}" }
            return KanIkkeOppdatereMeldekortbehandling.KjedeBleTattSamtidig(tatteKjeder).left()
        }

        logger.info { "Meldekort under behandling med id ${meldekort.id} oppdatert. Saksbehandler: ${kommando.saksbehandler.navIdent}" }
        return Pair(oppdatertSak, meldekort).right()
    }
}
