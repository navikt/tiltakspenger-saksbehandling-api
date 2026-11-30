package no.nav.tiltakspenger.saksbehandling.behandling.service.avslutt

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.avbryt.AvbrytRammebehandlingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.avbryt.KunneIkkeAvbryteBehandling
import no.nav.tiltakspenger.saksbehandling.behandling.service.SøknadService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelser
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkhendelseType
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.rammebehandling.genererSaksstatistikk
import java.time.Clock

class AvbrytSøknadOgBehandlingService(
    private val sakService: SakService,
    private val søknadService: SøknadService,
    private val statistikkService: StatistikkService,
    private val sessionFactory: SessionFactory,
    private val clock: Clock,
    private val rammebehandlingRepo: RammebehandlingRepo,
) {

    suspend fun avbrytSøknadOgBehandling(command: AvbrytRammebehandlingKommando): Either<KunneIkkeAvbryteBehandling, Sak> {
        val sak = sakService.hentForSaksnummer(command.saksnummer)
        val avbruttTidspunkt = nå(clock)
        val (oppdatertSak, avbruttSøknad, avbruttBehandling) = sak.avbrytSøknadOgBehandling(
            command = command,
            avbruttTidspunkt = avbruttTidspunkt,
        ).getOrElse { return it.left() }
        val statistikkhendelser = Statistikkhendelser(
            avbruttBehandling.genererSaksstatistikk(StatistikkhendelseType.AVSLUTTET_BEHANDLING),
        )
        val statistikkDto = statistikkService.generer(statistikkhendelser)
        sessionFactory.withTransactionContext { tx ->
            avbruttSøknad?.also {
                // Sak.avbrytSøknadOgBehandling avbryter bare søknaden når behandlingen er en søknadsbehandling.
                søknadService.lagreAvbruttSøknad(avbruttBehandling as Søknadsbehandling, tx)
            }
            rammebehandlingRepo.lagre(avbruttBehandling, tx)
            statistikkService.lagre(statistikkDto, tx)
            sakService.markerSkalSendesTilMeldekortApi(
                sakId = sak.id,
                sessionContext = tx,
            )
        }
        return oppdatertSak.right()
    }
}
