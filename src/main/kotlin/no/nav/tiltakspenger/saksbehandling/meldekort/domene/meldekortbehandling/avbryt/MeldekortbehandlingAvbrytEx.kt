package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.saksbehandling.felles.Avbrutt
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerEllerBeslutterRolle
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.klage.domene.vurder.fjernBehandlingId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingAvbrutt
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import java.time.LocalDateTime

/**
 * Saksbehandler avbryter en meldekortbehandling.
 * Meldekortene fra bruker som behandlingen er knyttet til, markeres som behandlet av den dersom [AvbrytMeldekortbehandlingKommando.markerMeldekortSomBehandlet] er satt, se [no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort.behandlingId].
 * Ellers kobles meldekortene fra behandlingen, slik at de igjen venter på behandling.
 */
fun Meldekortbehandling.avbryt(
    kommando: AvbrytMeldekortbehandlingKommando,
    tidspunkt: LocalDateTime,
): Either<KanIkkeAvbryteMeldekortbehandling, Meldekortbehandling> {
    kanAvbryte(kommando.saksbehandler).onLeft { return it.left() }

    val avbruttAv = kommando.saksbehandler.navIdent

    val avbruttMeldekort = this.avbryt(
        saksbehandlerIdent = avbruttAv,
        avbruttBegrunnelse = kommando.begrunnelse,
        tidspunkt = tidspunkt,
        markerMeldekortSomBehandlet = kommando.markerMeldekortSomBehandlet,
    )

    val oppdatertMeldekort = avbruttMeldekort.klagebehandling?.let { kl ->
        val oppdatertKlage = kl.fjernBehandlingId(
            behandlingId = avbruttMeldekort.id,
            saksbehandler = kommando.saksbehandler,
            sistEndret = tidspunkt,
        )
        avbruttMeldekort.copy(klagebehandling = oppdatertKlage)
    } ?: avbruttMeldekort

    return oppdatertMeldekort.right()
}

/**
 * Avgjør om [saksbehandler] kan avbryte meldekortbehandlingen.
 *
 * Krever at [saksbehandler] har rollen saksbehandler eller beslutter, og kaster [no.nav.tiltakspenger.saksbehandling.felles.exceptions.TilgangException] ellers.
 * Betingelsene speiler hvilke tilstander [avbryt] faktisk håndterer:
 *  - [MeldekortbehandlingStatus.UNDER_BEHANDLING]: kan avbrytes av saksbehandleren som er tildelt behandlingen.
 *  - [MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING]: kan avbrytes av saksbehandleren som sendte behandlingen til beslutning.
 *  - [MeldekortbehandlingStatus.UNDER_BESLUTNING]: kan avbrytes av beslutteren som er tildelt behandlingen.
 */
fun Meldekortbehandling.kanAvbryte(
    saksbehandler: Saksbehandler,
): Either<KanIkkeAvbryteMeldekortbehandling, Unit> {
    krevSaksbehandlerEllerBeslutterRolle(saksbehandler)
    return when (status) {
        MeldekortbehandlingStatus.UNDER_BEHANDLING,
        MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING,
        -> {
            if (this.saksbehandler != saksbehandler.navIdent) {
                KanIkkeAvbryteMeldekortbehandling.MåVæreSaksbehandlerForMeldekortet.left()
            } else {
                Unit.right()
            }
        }

        MeldekortbehandlingStatus.UNDER_BESLUTNING -> {
            if (this.beslutter != saksbehandler.navIdent) {
                KanIkkeAvbryteMeldekortbehandling.MåVæreBeslutterForMeldekortet.left()
            } else {
                Unit.right()
            }
        }

        MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING,
        MeldekortbehandlingStatus.GODKJENT,
        MeldekortbehandlingStatus.AUTOMATISK_BEHANDLET,
        MeldekortbehandlingStatus.AVBRUTT,
        -> KanIkkeAvbryteMeldekortbehandling.UgyldigStatus(status).left()
    }
}

/**
 * Avbryter en meldekortbehandling fordi det ikke lenger er rett til tiltakspenger i perioden.
 * Dette er en automatisk handling.
 * Meldekortene fra bruker som behandlingen er knyttet til, markeres som behandlet av den, som ved [avbryt].
 */
fun Meldekortbehandling.avbrytIkkeRettTilTiltakspenger(
    tidspunkt: LocalDateTime,
): MeldekortbehandlingAvbrutt {
    return avbryt(
        saksbehandlerIdent = AUTOMATISK_SAKSBEHANDLER_ID,
        avbruttBegrunnelse = "Ikke rett til tiltakspenger".toNonBlankString(),
        tidspunkt = tidspunkt,
        markerMeldekortSomBehandlet = true,
    )
}

private fun Meldekortbehandling.avbryt(
    saksbehandlerIdent: String,
    avbruttBegrunnelse: NonBlankString,
    tidspunkt: LocalDateTime,
    markerMeldekortSomBehandlet: Boolean,
): MeldekortbehandlingAvbrutt {
    when (status) {
        MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING,
        MeldekortbehandlingStatus.UNDER_BEHANDLING,
        MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING,
        MeldekortbehandlingStatus.UNDER_BESLUTNING,
        -> Unit

        MeldekortbehandlingStatus.GODKJENT,
        MeldekortbehandlingStatus.AUTOMATISK_BEHANDLET,
        MeldekortbehandlingStatus.AVBRUTT,
        -> throw IllegalStateException("Kan ikke avbryte en meldekortbehandling med status $status")
    }

    return MeldekortbehandlingAvbrutt(
        id = id,
        sakId = sakId,
        saksnummer = saksnummer,
        fnr = fnr,
        opprettet = opprettet,
        simulering = simulering,
        saksbehandler = saksbehandler,
        navkontor = navkontor,
        begrunnelse = begrunnelse,
        attesteringer = attesteringer,
        avbrutt = Avbrutt(
            tidspunkt = tidspunkt,
            saksbehandler = saksbehandlerIdent,
            begrunnelse = avbruttBegrunnelse,
        ),
        sistEndret = tidspunkt,
        fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
        meldeperioder = if (markerMeldekortSomBehandlet) {
            meldeperioder?.markerBrukersMeldekortSomBehandlet()
        } else {
            meldeperioder?.fjernBrukersMeldekort()
        },
        skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
        skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
        skalJournalføreNotat = skalJournalføreNotat,
        beslutterEndringer = beslutterEndringer,
        prioritering = prioritering,
        ventestatus = ventestatus,
        klagebehandling = klagebehandling,
        // En avbrutt behandling samler ikke lenger meldekort.
        erAkkumulator = false,
    )
}
