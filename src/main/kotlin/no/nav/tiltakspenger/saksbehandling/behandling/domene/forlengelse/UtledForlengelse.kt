package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.IkkeTomPeriodisering
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.libs.periodisering.tilSammenhengendePeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV1
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.InnvilgelsesperiodeKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeForlenge
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import java.time.LocalDate

/**
 * Verdiene en forlengelse lagres og beregnes med, utledet fra ny til og med-dato og vedtaket som forlenges.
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
 * Utleder innvilgelsesperiodene og barnetillegget til forlengelsen [revurdering] når saksbehandler har valgt [tiltaksdeltakelser] og [antallDagerPerMeldeperiode].
 *
 * Hver tiltaksdeltakelse forlenges fra dagen etter vedtaket som forlenges, til og med sin egen til og med-dato.
 * Forlengelsen varer til og med den seneste av dem.
 * Tiltaksdeltakelsene må være blant [tiltaksdeltakelserSomKanForlenges].
 * Forlengelsen kan ikke overlappe andre vedtak, og hver tiltaksdeltakelse i saksopplysningene må dekke hele perioden den forlenges for.
 * Innvilgelsesperioden deles opp der antall dager per meldeperiode endrer seg, og der en av tiltaksdeltakelsene slutter.
 *
 * @param antallDagerPerMeldeperiode Velges av saksbehandler, og må dekke hele forlengelsen uten hull.
 * Antall dager i vedtaket som forlenges kan være felles for flere tiltaksdeltakelser, og sier da ikke hvor mange av dagene som gjaldt deltakelsen som forlenges.
 * @param barnetillegg Barnetillegget saksbehandler har valgt.
 * Er det null, utledes det fra vedtaket som forlenges, se [utledBarnetilleggForForlengelse].
 * Kan det ikke utledes, videreføres antall barn i vedtaket uendret, og saksbehandler må vurdere barnetillegget selv.
 */
fun Sak.utledForlengelse(
    revurdering: Revurdering,
    tiltaksdeltakelser: ForlengedeTiltaksdeltakelser,
    antallDagerPerMeldeperiode: IkkeTomPeriodisering<AntallDagerForMeldeperiode>,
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

    if (tiltaksdeltakelser.verdier.any { !it.tilOgMed.isAfter(forlenger.sisteInnvilgedeDag) }) {
        return KanIkkeForlenge.TilOgMedMåVæreEtterVedtaket(forlenger.sisteInnvilgedeDag).left()
    }

    val forlengelsesperiode = forlenger.forlengesFraOgMed til tiltaksdeltakelser.tilOgMed
    if (rammevedtaksliste.tidslinje.overlapper(forlengelsesperiode)) {
        return KanIkkeForlenge.OverlapperAndreVedtak(forlengelsesperiode).left()
    }

    val kanForlenges = tiltaksdeltakelserSomKanForlenges(forlenger, revurdering.saksopplysninger)
    tiltaksdeltakelser.verdier.forEach { valgt ->
        val tiltaksdeltakelse = kanForlenges.find { it.internDeltakelseId == valgt.tiltaksdeltakerId }
            ?: return KanIkkeForlenge.TiltaksdeltakelsenKanIkkeForlenges(valgt.tiltaksdeltakerId).left()

        val periode = forlenger.forlengesFraOgMed til valgt.tilOgMed
        val deltakelsesperiode = tiltaksdeltakelse.lukketPeriode
        if (deltakelsesperiode == null || !deltakelsesperiode.inneholderHele(periode)) {
            return KanIkkeForlenge.TiltaksdeltakelsenDekkerIkkeForlengelsen(periode).left()
        }
    }

    if (antallDagerPerMeldeperiode !is SammenhengendePeriodisering || antallDagerPerMeldeperiode.totalPeriode != forlengelsesperiode) {
        return KanIkkeForlenge.AntallDagerDekkerIkkeForlengelsen(forlengelsesperiode).left()
    }

    val valgtBarnetillegg = barnetillegg?.let {
        it.tilBarnetillegg(nonEmptyListOf(forlengelsesperiode)).getOrElse { feil -> return KanIkkeForlenge.UgyldigBarnetillegg(feil).left() }
    }

    val utledetBarnetillegg = utledBarnetilleggForForlengelse(
        tiltaksdeltakerIder = tiltaksdeltakelser.tiltaksdeltakerIder,
        sisteInnvilgedeDag = forlenger.sisteInnvilgedeDag,
        innvilgelsesperiode = forlengelsesperiode,
    )

    return UtledetForlengelse(
        innvilgelsesperioder = antallDagerPerMeldeperiode.kombiner(
            tiltaksdeltakelser.periodisering(forlenger.forlengesFraOgMed),
        ) { antallDager, tiltaksdeltakerIder -> antallDager to tiltaksdeltakerIder }
            .map { (antallDager, tiltaksdeltakerIder), periode ->
                InnvilgelsesperiodeKommando(
                    periode = periode,
                    internDeltakelseIder = tiltaksdeltakerIder,
                    antallDagerPerMeldeperiode = antallDager,
                )
            },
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

/**
 * Tiltaksdeltakelsene som forlenges på hver dag i forlengelsen, som starter [fraOgMed].
 * Alle tiltaksdeltakelsene starter samme dag, så periodene deles bare der en av dem slutter.
 */
private fun ForlengedeTiltaksdeltakelser.periodisering(
    fraOgMed: LocalDate,
): SammenhengendePeriodisering<NonEmptyList<TiltaksdeltakerId>> {
    val sluttdatoer = verdier.map { it.tilOgMed }.distinct().sorted()
    return sluttdatoer.mapIndexed { index, tilOgMed ->
        val periode = (if (index == 0) fraOgMed else sluttdatoer[index - 1].plusDays(1)) til tilOgMed
        PeriodeMedVerdi(
            verdi = verdier.filter { !it.tilOgMed.isBefore(tilOgMed) }.map { it.tiltaksdeltakerId }.toNonEmptyListOrThrow(),
            periode = periode,
        )
    }.tilSammenhengendePeriodisering()
}
