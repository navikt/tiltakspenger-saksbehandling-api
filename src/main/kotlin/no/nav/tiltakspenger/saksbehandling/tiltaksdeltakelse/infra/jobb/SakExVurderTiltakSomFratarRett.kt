package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb

import no.nav.tiltakspenger.libs.periode.LukketEllerÅpenPeriode
import no.nav.tiltakspenger.libs.periode.Overlapp
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.felles.overlapperMed
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http.tiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.Endret
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.EndretMedÅpenUbestemtRevurdering
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.IngenEndring
import java.time.Clock

/**
 * Vurderer en deltakelse i et tiltak som fratar retten til tiltakspenger (lønnstilskudd) mot saken.
 * Bare en deltakelse med status deltar følges opp, og da som [TiltaksdeltakerEndring.HarTiltakSomFratarRett].
 * Saksbehandler tar stilling til deltakelsen, siden vi ikke kan utlede hvilken revurdering den skal gi.
 *
 * - Har saken en åpen ubestemt revurdering, legges endringen til som en ny grunn i den.
 * Er den allerede den sist tillagte grunnen for deltakelsen, er den fanget opp, og det gis [IngenEndring].
 * - Har saken en annen åpen behandling, følges endringen ikke opp, siden saksbehandler da allerede ser på saken.
 * - Ellers opprettes en ubestemt revurdering dersom deltakelsen kan overlappe med en gjeldende innvilgelse, se [harInnvilgelseSomKanOverlappeMed].
 */
fun Sak.vurderTiltakSomFratarRett(
    tiltaksdeltakerId: TiltaksdeltakerId,
    deltakelse: Tiltaksdeltakelse.FratarRett,
    clock: Clock,
): VurdertTiltaksdeltakerEndring {
    if (deltakelse.tiltakDeltakerstatus(clock) != TiltakDeltakerstatus.Deltar) {
        return IngenEndring
    }

    val endring = TiltaksdeltakerEndring.HarTiltakSomFratarRett

    val ubestemtRevurdering = rammebehandlinger.åpneBehandlinger
        .filterIsInstance<Revurdering>()
        .firstOrNull { it.resultat is Revurderingsresultat.Ubestemt }

    return when {
        ubestemtRevurdering != null -> if (ubestemtRevurdering.automatiskOpprettedeGrunner!!.sisteFor(tiltaksdeltakerId)?.endring == endring) {
            IngenEndring
        } else {
            EndretMedÅpenUbestemtRevurdering(endring = endring, revurdering = ubestemtRevurdering)
        }

        rammebehandlinger.harÅpenBehandling -> Endret(endring = endring, automatiskRevurdering = null)

        harInnvilgelseSomKanOverlappeMed(deltakelse.periode) -> Endret(endring = endring, automatiskRevurdering = AutomatiskRevurderingAvEndring.Ubestemt)

        else -> IngenEndring
    }
}

/**
 * Om en deltakelse i et tiltak som fratar rett, som vi ikke har lagret fra før, kan påvirke saken og derfor skal lagres og vurderes av jobben.
 * Det gjelder når saken har en åpen behandling, eller en innvilgelse som kan overlappe med [periode].
 */
fun Sak.kanPåvirkesAvNyDeltakelseSomFratarRett(periode: LukketEllerÅpenPeriode?): Boolean =
    rammebehandlinger.harÅpenBehandling || harInnvilgelseSomKanOverlappeMed(periode)

/**
 * Om [periode] overlapper, eller kan overlappe, med en gjeldende innvilgelse på saken.
 * En ukjent dato kan gi overlapp, og regnes derfor som overlapp, se [Overlapp.Kanskje].
 * Er perioden ukjent, kan den overlappe med alle innvilgelser.
 */
fun Sak.harInnvilgelseSomKanOverlappeMed(periode: LukketEllerÅpenPeriode?): Boolean =
    rammevedtaksliste.innvilgelsesperioder.perioder.any { innvilgelsesperiode ->
        periode == null || periode.overlapperMed(innvilgelsesperiode) != Overlapp.Nei
    }
