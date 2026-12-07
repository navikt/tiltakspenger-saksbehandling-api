package no.nav.tiltakspenger.saksbehandling.behandling.service.behandling

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter.KanIkkeKonvertereRevurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter.KonverterRevurderingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter.KonvertertRevurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter.konverterRevurdering
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import java.time.Clock

class KonverterRevurderingService(
    private val sakService: SakService,
    private val rammebehandlingRepo: RammebehandlingRepo,
    private val sessionFactory: SessionFactory,
    private val statistikkService: StatistikkService,
    private val clock: Clock,
) {
    /**
     * En revurdering som tildeles i samme handling, lagres bare hvis den fortsatt er slik den ble lastet, se [RammebehandlingRepo.tildelOgKonverterUbestemtRevurdering].
     */
    suspend fun konverter(kommando: KonverterRevurderingKommando): Either<KanIkkeKonvertereRevurdering, KonvertertRevurdering> {
        val sak = sakService.hentForSakId(kommando.sakId)
        val konvertert = sak.konverterRevurdering(kommando, clock).getOrElse { return it.left() }

        if (!konvertert.bleTildelt) {
            rammebehandlingRepo.lagre(konvertert.revurdering)
            return konvertert.right()
        }

        val statistikkDTO = statistikkService.generer(konvertert.statistikkhendelser)
        val lagret = sessionFactory.withTransactionContext { tx ->
            rammebehandlingRepo.tildelOgKonverterUbestemtRevurdering(konvertert.revurdering, tx).also {
                if (it) statistikkService.lagre(statistikkDTO, tx)
            }
        }
        return if (lagret) konvertert.right() else KanIkkeKonvertereRevurdering.BehandlingenErEndret.left()
    }
}
