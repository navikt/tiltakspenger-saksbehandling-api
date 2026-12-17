package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.flatMap
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.leggSammen
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.IkkeTomPeriodisering
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV1
import no.nav.tiltakspenger.saksbehandling.behandling.domene.InnvilgelsesperiodeKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.harReversertOpphør
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeForlenge
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.omgjøring.OmgjørRammevedtak
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.vedtak.forlengelsenKanDekke

/**
 * Verdiene en forlengelse lagres og beregnes med, utledet fra periodene saksbehandler har valgt og vedtaket som forlenges.
 *
 * @param omgjørRammevedtak Delen av vedtaket som forlenges, og stans eller opphør av andre tiltaksdeltakelser, som forlengelsen overlapper.
 * Er tom når forlengelsen starter dagen etter vedtaket og ikke overlapper andre vedtak.
 */
data class UtledetForlengelse(
    val innvilgelsesperioder: IkkeTomPeriodisering<InnvilgelsesperiodeKommando>,
    val barnetillegg: Barnetillegg,
    val kanIkkeUtledeBarnetillegg: Boolean,
    val omgjørRammevedtak: OmgjørRammevedtak,
) {
    val forlengelsesperiode: Periode = innvilgelsesperioder.totalPeriode

    val barnetilleggsperioder: IkkeTomPeriodisering<AntallBarn> by lazy { barnetillegg.periodisering(innvilgelsesperioder.perioder) }
}

/**
 * Utleder barnetillegget til forlengelsen [revurdering] og validerer [innvilgelsesperioder] saksbehandler har valgt.
 *
 * Saksbehandler velger periodene for hver tiltaksdeltakelse og antall dager per meldeperiode, på samme måte som ved en innvilgelse.
 * Tiltaksdeltakelsene må være blant [tiltaksdeltakelserIForlengetVedtak].
 * Hver av dem forlenges fra dagen etter at den sist var innvilget i vedtaket, og kan ha hull senere i forlengelsen.
 * Forlengelsen starter på den første dagen som forlenges, eller dagen etter vedtaket om ingen tiltaksdeltakelser forlenges tidligere.
 * Dagene i hullene innvilges ikke, som ved en innvilgelse.
 * Starter den inne i vedtaket, omgjør den slutten av vedtaket, og tiltaksdeltakelsene som er innvilget der, må videreføres.
 * Hver tiltaksdeltakelse i saksopplysningene må dekke periodene den innvilges for i forlengelsen.
 * Forlengelsen kan ikke ha reversert opphør, og kan bare overlappe andre vedtak der de stanser eller opphører andre tiltaksdeltakelser, se [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelsenKanDekke].
 *
 * @param barnetillegg Barnetillegget saksbehandler har valgt.
 * Overlapper forlengelsen vedtaket, må det være likt vedtaket i overlappen, mens antall dager per meldeperiode kan endres der.
 * Er det null, utledes det fra vedtaket som forlenges, se [utledBarnetilleggForForlengelse].
 * Overlapper forlengelsen vedtaket, må det utledede barnetillegget være likt vedtaket i overlappen.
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

    val tiltaksdeltakelserIVedtaket = tiltaksdeltakelserIForlengetVedtak(forlenger, revurdering.saksopplysninger)
    val nyePerioderPerTiltaksdeltakelse = innvilgelsesperioder.perioderMedVerdi.toList().flatMap { (innvilgelsesperiode, periode) ->
        innvilgelsesperiode.internDeltakelseIder.toList().map { tiltaksdeltakerId ->
            val tiltaksdeltakelse = tiltaksdeltakelserIVedtaket.find { it.internDeltakelseId == tiltaksdeltakerId }
                ?: return KanIkkeForlenge.TiltaksdeltakelsenKanIkkeForlenges(tiltaksdeltakerId).left()

            val deltakelse = revurdering.saksopplysninger.getTiltaksdeltakelse(tiltaksdeltakerId)
            if (deltakelse?.lukketPeriode?.inneholderHele(periode) != true) {
                return KanIkkeForlenge.TiltaksdeltakelsenDekkerIkkeForlengelsen(periode).left()
            }
            // Gjelder også periodene som videreføres fra vedtaket, siden de innvilges på nytt i forlengelsen.
            if (!deltakelse.kanInnvilges) {
                return KanIkkeForlenge.TiltaksdeltakelsenKanIkkeForlenges(tiltaksdeltakerId).left()
            }

            val nyePerioder = periode.trekkFra(tiltaksdeltakelse.innvilgetIVedtaket)
            if (nyePerioder.isNotEmpty() && !tiltaksdeltakelse.kanForlenges) {
                return KanIkkeForlenge.TiltaksdeltakelsenKanIkkeForlenges(tiltaksdeltakerId).left()
            }
            tiltaksdeltakelse to nyePerioder
        }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, perioder) -> perioder.flatten().leggSammen() }

    // Hver tiltaksdeltakelse forlenges fra dagen etter at den sist var innvilget i vedtaket.
    nyePerioderPerTiltaksdeltakelse.forEach { (tiltaksdeltakelse, nyePerioder) ->
        if (nyePerioder.isNotEmpty() && nyePerioder.first().fraOgMed != tiltaksdeltakelse.forlengesFraOgMed) {
            return KanIkkeForlenge.MåForlengesFra(tiltaksdeltakelse.internDeltakelseId, tiltaksdeltakelse.forlengesFraOgMed).left()
        }
    }
    val nyePerioder = nyePerioderPerTiltaksdeltakelse.values.flatten()

    val førsteDagSomForlenges = minOf(nyePerioder.minOfOrNull { it.fraOgMed } ?: forlenger.forlengesFraOgMed, forlenger.forlengesFraOgMed)
    if (forlengelsesperiode.fraOgMed != førsteDagSomForlenges) {
        return KanIkkeForlenge.MåStarte(førsteDagSomForlenges).left()
    }

    val omgjørRammevedtak = rammevedtaksliste.finnVedtakSomOmgjøres(forlengelsesperiode)
    if (!rammevedtaksliste.forlengelsenKanDekke(rammevedtaksliste.hentRammevedtakForId(forlenger.rammevedtakId), forlengelsesperiode)) {
        return KanIkkeForlenge.OverlapperAndreVedtak(forlengelsesperiode).left()
    }

    val videreførtPeriode = when {
        forlengelsesperiode.fraOgMed < forlenger.forlengesFraOgMed -> Periode(forlengelsesperiode.fraOgMed, forlenger.sisteInnvilgedeDag)
        else -> null
    }
    if (videreførtPeriode != null) {
        tiltaksdeltakelserIVedtaket.forEach { tiltaksdeltakelse ->
            val innvilgetIForlengelsen = innvilgelsesperioder.perioderMedVerdi
                .filter { (innvilgelsesperiode) -> tiltaksdeltakelse.internDeltakelseId in innvilgelsesperiode.internDeltakelseIder }
                .map { it.periode }
            tiltaksdeltakelse.innvilgetIVedtaket
                .mapNotNull { it.overlappendePeriode(videreførtPeriode) }
                .flatMap { it.trekkFra(innvilgetIForlengelsen) }
                .firstOrNull()
                ?.let { return KanIkkeForlenge.MåVidereføreVedtaket(tiltaksdeltakelse.internDeltakelseId, it).left() }
        }
    }

    val valgtBarnetillegg = barnetillegg?.let {
        it.tilBarnetillegg(innvilgelsesperioder.perioder).getOrElse { feil -> return KanIkkeForlenge.UgyldigBarnetillegg(feil).left() }
    }
    if (valgtBarnetillegg != null && videreførtPeriode != null && !erLiktVedtaket(valgtBarnetillegg.periodisering(innvilgelsesperioder.perioder), videreførtPeriode)) {
        return KanIkkeForlenge.MåVidereføreBarnetillegget(videreførtPeriode).left()
    }

    val utledetBarnetillegg = utledBarnetilleggForForlengelse(
        tiltaksdeltakerIder = innvilgelsesperioder.verdier.flatMap { it.internDeltakelseIder }.distinct().toNonEmptyListOrThrow(),
        sisteInnvilgedeDag = forlenger.sisteInnvilgedeDag,
        innvilgelsesperioder = innvilgelsesperioder.perioder,
    ).flatMap { utledet ->
        when {
            videreførtPeriode == null || erLiktVedtaket(utledet.periodisering(innvilgelsesperioder.perioder), videreførtPeriode) -> utledet.right()
            else -> ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG.left()
        }
    }

    return UtledetForlengelse(
        innvilgelsesperioder = innvilgelsesperioder,
        barnetillegg = valgtBarnetillegg ?: utledetBarnetillegg.getOrElse {
            videreførBarnetillegg(forlenger, innvilgelsesperioder.perioder, videreførtPeriode)
        },
        kanIkkeUtledeBarnetillegg = utledetBarnetillegg.isLeft(),
        omgjørRammevedtak = omgjørRammevedtak,
    ).right()
}

/** Om [antallBarn] er likt barnetillegget i vedtakene på hver dag i [videreførtPeriode], der dager uten barnetillegg regnes som 0 barn. */
private fun Sak.erLiktVedtaket(antallBarn: IkkeTomPeriodisering<AntallBarn>, videreførtPeriode: Periode): Boolean {
    return videreførtPeriode.tilDager().all { dag ->
        (antallBarn.hentVerdiForDag(dag) ?: AntallBarn.ZERO) == (rammevedtaksliste.barnetilleggsperioder.hentVerdiForDag(dag) ?: AntallBarn.ZERO)
    }
}

/**
 * Barnetillegget når det ikke kan utledes fra vedtaket som forlenges.
 * Antall barn i vedtaket videreføres uendret i [videreførtPeriode], og antall barn på siste innvilgede dag i vedtaket i resten av forlengelsen.
 * Dagene mellom [innvilgelsesperioder] har ikke barnetillegg.
 */
private fun Sak.videreførBarnetillegg(
    forlenger: ForlengerRammevedtak,
    innvilgelsesperioder: NonEmptyList<Periode>,
    videreførtPeriode: Periode?,
): BarnetilleggV1 {
    val antallBarnPåSisteInnvilgedeDag = rammevedtaksliste.barnetilleggsperioder.hentVerdiForDag(forlenger.sisteInnvilgedeDag) ?: AntallBarn.ZERO
    val forlengelsesperiode = innvilgelsesperioder.first().fraOgMed til innvilgelsesperioder.last().tilOgMed
    val antallBarn = SammenhengendePeriodisering(antallBarnPåSisteInnvilgedeDag, forlengelsesperiode).let { utenVidereført ->
        when (videreførtPeriode) {
            null -> utenVidereført

            else -> rammevedtaksliste.barnetilleggsperioder.krymp(videreførtPeriode).perioderMedVerdi
                .fold(utenVidereført) { acc, (antall, periode) -> acc.setVerdiForDelperiode(antall, periode) as SammenhengendePeriodisering }
        }
    }.krympTilInnvilgelsesperioder(innvilgelsesperioder)
    return BarnetilleggV1(
        periodisering = antallBarn,
        begrunnelse = lagBegrunnelseBarnetillegg(antallBarnIVedtaket = antallBarnPåSisteInnvilgedeDag, antallBarn = antallBarn),
    )
}
