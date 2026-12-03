package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.IkkeTomPeriodisering
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV1
import no.nav.tiltakspenger.saksbehandling.behandling.domene.InnvilgelsesperiodeKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.harReversertOpphør
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeForlenge
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.sak.Sak

/**
 * Verdiene en forlengelse lagres og beregnes med, utledet fra periodene saksbehandler har valgt og vedtaket som forlenges.
 */
data class UtledetForlengelse(
    val innvilgelsesperioder: IkkeTomPeriodisering<InnvilgelsesperiodeKommando>,
    val barnetillegg: Barnetillegg,
    val kanIkkeUtledeBarnetillegg: Boolean,
) {
    val forlengelsesperiode: Periode = innvilgelsesperioder.totalPeriode

    val barnetilleggsperioder: IkkeTomPeriodisering<AntallBarn> by lazy { barnetillegg.periodisering(innvilgelsesperioder.perioder) }
}

/**
 * Utleder barnetillegget til forlengelsen [revurdering] og validerer [innvilgelsesperioder] saksbehandler har valgt.
 *
 * Saksbehandler velger periodene for hver tiltaksdeltakelse og antall dager per meldeperiode, på samme måte som ved en innvilgelse.
 * Forlengelsen må starte dagen etter vedtaket som forlenges, og kan ikke ha hull.
 * Tiltaksdeltakelsene må være blant [tiltaksdeltakelserSomKanForlenges], og hver tiltaksdeltakelse i saksopplysningene må dekke periodene den forlenges for.
 * Forlengelsen kan ikke overlappe andre vedtak, og kan ikke ha reversert opphør.
 *
 * @param barnetillegg Barnetillegget saksbehandler har valgt.
 * Er det null, utledes det fra vedtaket som forlenges, se [utledBarnetilleggForForlengelse].
 * Kan det ikke utledes, videreføres antall barn i vedtaket uendret, og saksbehandler må vurdere barnetillegget selv.
 */
fun Sak.utledForlengelse(
    revurdering: Revurdering,
    innvilgelsesperioder: IkkeTomPeriodisering<InnvilgelsesperiodeKommando>,
    barnetillegg: ValgtBarnetillegg?,
): Either<KanIkkeForlenge, UtledetForlengelse> {
    val resultat = revurdering.resultat
    require(resultat is Revurderingsresultat.Forlengelse) {
        "Behandlingen ${revurdering.id} er ikke en forlengelse, men ${resultat.javaClass.simpleName}"
    }
    val forlenger = resultat.forlenger

    if (!rammevedtaksliste.kanFortsattForlenges(forlenger)) {
        return KanIkkeForlenge.VedtaketKanIkkeLengerForlenges.left()
    }

    if (innvilgelsesperioder.harReversertOpphør) {
        return KanIkkeForlenge.KanIkkeHaReversertOpphør.left()
    }

    val forlengelsesperiode = innvilgelsesperioder.totalPeriode
    if (forlengelsesperiode.fraOgMed != forlenger.forlengesFraOgMed) {
        return KanIkkeForlenge.MåStarteDagenEtterVedtaket(forlenger.forlengesFraOgMed).left()
    }

    if (!innvilgelsesperioder.erSammenhengende) {
        return KanIkkeForlenge.KanIkkeHaHull(forlengelsesperiode).left()
    }

    if (rammevedtaksliste.tidslinje.overlapper(forlengelsesperiode)) {
        return KanIkkeForlenge.OverlapperAndreVedtak(forlengelsesperiode).left()
    }

    val kanForlenges = tiltaksdeltakelserSomKanForlenges(forlenger, revurdering.saksopplysninger)
    innvilgelsesperioder.verdier.forEach { innvilgelsesperiode ->
        innvilgelsesperiode.internDeltakelseIder.forEach { tiltaksdeltakerId ->
            val tiltaksdeltakelse = kanForlenges.find { it.internDeltakelseId == tiltaksdeltakerId }
                ?: return KanIkkeForlenge.TiltaksdeltakelsenKanIkkeForlenges(tiltaksdeltakerId).left()

            val deltakelsesperiode = tiltaksdeltakelse.lukketPeriode
            if (deltakelsesperiode == null || !deltakelsesperiode.inneholderHele(innvilgelsesperiode.periode)) {
                return KanIkkeForlenge.TiltaksdeltakelsenDekkerIkkeForlengelsen(innvilgelsesperiode.periode).left()
            }
        }
    }

    val valgtBarnetillegg = barnetillegg?.let {
        it.tilBarnetillegg(nonEmptyListOf(forlengelsesperiode)).getOrElse { feil -> return KanIkkeForlenge.UgyldigBarnetillegg(feil).left() }
    }

    val utledetBarnetillegg = utledBarnetilleggForForlengelse(
        tiltaksdeltakerIder = innvilgelsesperioder.verdier.flatMap { it.internDeltakelseIder }.distinct().toNonEmptyListOrThrow(),
        sisteInnvilgedeDag = forlenger.sisteInnvilgedeDag,
        innvilgelsesperiode = forlengelsesperiode,
    )

    return UtledetForlengelse(
        innvilgelsesperioder = innvilgelsesperioder,
        barnetillegg = valgtBarnetillegg ?: utledetBarnetillegg.getOrElse {
            val antallBarnIVedtaket = rammevedtaksliste.barnetilleggsperioder.hentVerdiForDag(forlenger.sisteInnvilgedeDag) ?: AntallBarn.ZERO
            val antallBarn = SammenhengendePeriodisering(antallBarnIVedtaket, forlengelsesperiode)
            BarnetilleggV1(
                periodisering = antallBarn,
                begrunnelse = lagBegrunnelseBarnetillegg(antallBarnIVedtaket = antallBarnIVedtaket, antallBarn = antallBarn),
            )
        },
        kanIkkeUtledeBarnetillegg = utledetBarnetillegg.isLeft(),
    ).right()
}
