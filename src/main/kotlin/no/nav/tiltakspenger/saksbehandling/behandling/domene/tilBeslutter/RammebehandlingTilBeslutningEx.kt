package no.nav.tiltakspenger.saksbehandling.behandling.domene.tilBeslutter

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus.UNDER_BEHANDLING
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus.UNDER_BESLUTNING
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.felles.RammebehandlingBeslutterEndringer
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import java.time.Clock

/**
 * Sender rammebehandlingen til beslutning.
 * Forutsetningene håndheves av [kanSendeTilBeslutning], og feilene derfra returneres som venstre-verdi.
 */
fun Rammebehandling.tilBeslutning(
    kommando: SendBehandlingTilBeslutningKommando,
    clock: Clock,
): Either<KanIkkeSendeRammebehandlingTilBeslutter, Rammebehandling> {
    kanSendeTilBeslutning(kommando.saksbehandler).onLeft { return it.left() }

    val status = if (beslutter == null) KLAR_TIL_BESLUTNING else UNDER_BESLUTNING
    val sendtTilBeslutning = nå(clock)
    val attesteringer = attesteringer.leggTil(
        Attestering.SendtTilBeslutning(
            tidspunkt = sendtTilBeslutning,
            utførtAv = kommando.saksbehandler.navIdent,
            meldingTilBeslutter = kommando.meldingTilBeslutter,
        ),
    )

    return when (this) {
        is Revurdering -> this.copy(
            status = status,
            sendtTilBeslutning = sendtTilBeslutning,
            attesteringer = attesteringer,
            sistEndret = sendtTilBeslutning,
            // resetter endringer beslutter har gjort, da saksbehandler nå får mulighet til å endre valgene igjen
            beslutterEndringer = RammebehandlingBeslutterEndringer(
                skalJournalføreNotat = null,
            ),
        )

        is Søknadsbehandling -> this.copy(
            status = status,
            sendtTilBeslutning = sendtTilBeslutning,
            attesteringer = attesteringer,
            sistEndret = sendtTilBeslutning,
            // resetter endringer beslutter har gjort, da saksbehandler nå får mulighet til å endre valgene igjen
            beslutterEndringer = RammebehandlingBeslutterEndringer(
                skalJournalføreNotat = null,
            ),
        )
    }.right()
}

/**
 * Avgjør om [saksbehandler] kan sende rammebehandlingen til beslutning.
 *
 * Krever at [saksbehandler] har rollen saksbehandler, og kaster [no.nav.tiltakspenger.saksbehandling.felles.exceptions.TilgangException] ellers.
 * Betingelsene speiler hvilke tilstander [tilBeslutning] faktisk håndterer:
 *  - behandlingen kan ikke eies av en annen saksbehandler
 *  - behandlingen må være [UNDER_BEHANDLING] eller [UNDER_AUTOMATISK_BEHANDLING]
 *  - behandlingen kan ikke stå på vent
 *  - innvilgelsesperiodene må passe med tiltaksdeltakelsene i saksopplysningene
 *  - behandlingen må ha vedtaksperiode og være ferdig utfylt
 *  - begrunnelsene som er valgt å journalføre som notat, må være utfylt
 */
fun Rammebehandling.kanSendeTilBeslutning(saksbehandler: Saksbehandler): Either<KanIkkeSendeRammebehandlingTilBeslutter, Unit> {
    krevSaksbehandlerRolle(saksbehandler)
    if (this.saksbehandler != null && this.saksbehandler != saksbehandler.navIdent) {
        return KanIkkeSendeRammebehandlingTilBeslutter.BehandlingenEiesAvAnnenSaksbehandler(this.saksbehandler!!)
            .left()
    }
    if (status != UNDER_BEHANDLING && status != UNDER_AUTOMATISK_BEHANDLING) {
        return KanIkkeSendeRammebehandlingTilBeslutter.MåVæreUnderBehandlingEllerAutomatisk.left()
    }
    if (ventestatus.erSattPåVent) {
        return KanIkkeSendeRammebehandlingTilBeslutter.ErPaVent.left()
    }
    innvilgelsesperioder?.ugyldigePerioder(saksopplysninger.tiltaksdeltakelser)?.let {
        return KanIkkeSendeRammebehandlingTilBeslutter.InnvilgelsenPasserIkkeMedTiltaksdeltakelsene(it).left()
    }
    if (vedtaksperiode == null || !erFerdigutfylt()) {
        return KanIkkeSendeRammebehandlingTilBeslutter.ErIkkeFerdigutfylt.left()
    }
    if (skalJournalføreNotat.vilkårsvurdering && begrunnelseVilkårsvurdering == null) {
        return KanIkkeSendeRammebehandlingTilBeslutter.MåHaBegrunnelseForÅJournalføreNotat.left()
    }
    if (skalJournalføreNotat.barnetillegg && barnetillegg?.begrunnelse == null) {
        return KanIkkeSendeRammebehandlingTilBeslutter.MåHaBegrunnelseForBarnetilleggForÅJournalføreNotat.left()
    }

    return Unit.right()
}
