package no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskForlengelse

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.libs.dato.norskDatoFormatter
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.BarnSomFyller16
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.utledBarnetilleggForForlengelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.medPaddingForAndreYtelser
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.harSammeDeltakelsesmengde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.tilDeltakelsestilstand
import no.nav.tiltakspenger.saksbehandling.vedtak.forlengelsenKanDekke
import java.time.LocalDate

/**
 * Det systemet har utledet for å kunne fylle ut en automatisk opprettet forlengelse uten saksbehandler.
 *
 * @param innvilgelsesperiode Fra dagen etter siste innvilgede dag i det gjeldende vedtaket, til ny sluttdato for deltakelsen.
 * @param antallDagerPerMeldeperiode Videreført fra det gjeldende vedtaket.
 * @param barnetillegg Dekker hele [innvilgelsesperiode], se [utledBarnetilleggForForlengelse].
 * Begrunnelsen er null dersom forlengelsen ikke har barnetillegg.
 * @param begrunnelse Begrunnelsen for vilkårsvurderingen.
 * @param fritekstTilVedtaksbrev Forklarer forlengelsen for bruker i vedtaksbrevet, se [lagFritekstTilVedtaksbrev].
 * Brukes bare for automatiske forlengelser som ble opprettet som revurdering til innvilgelse, siden vedtaksbrevet for forlengelser forklarer forlengelsen selv.
 */
data class AutomatiskForlengelse(
    val innvilgelsesperiode: Periode,
    val antallDagerPerMeldeperiode: AntallDagerForMeldeperiode,
    val barnetillegg: Barnetillegg,
    val tiltaksdeltakerId: TiltaksdeltakerId,
    val begrunnelse: Begrunnelse,
    val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev,
) {
    val antallBarn: SammenhengendePeriodisering<AntallBarn> = barnetillegg.periodisering(nonEmptyListOf(innvilgelsesperiode)).let {
        require(it is SammenhengendePeriodisering && it.totalPeriode == innvilgelsesperiode) {
            "Barnetillegget må dekke hele innvilgelsesperioden $innvilgelsesperiode, men dekket ${it.perioder}"
        }
        it
    }
}

/**
 * Utleder verdiene for å fylle ut en forlengelse av [tiltaksdeltakerId] uten saksbehandler.
 * Gir alle grunnene til at forlengelsen må behandles manuelt dersom verdiene ikke kan utledes med stor sikkerhet.
 * Sjekker som bygger på en verdi som ikke kunne utledes, hoppes over, slik at saksbehandler ikke får følgefeil.
 *
 * En forlengelse kan automatiseres når tiltaksdeltakelsen er utvidet fremover i tid fra et gjeldende vedtak, og vedtaket ikke er stanset eller opphørt.
 * Det gjeldende vedtaket er det siste vedtaket i den innvilgede tidslinjen som innvilger for [tiltaksdeltakerId].
 * Innvilgelsen må fortsatt gjelde helt frem til vedtakets opprinnelige sluttdato, og den må ha gått frem til deltakelsens tidligere sluttdato.
 * Jobben oppretter ikke forlengelsen når innvilgelsen slutter før deltakelsen, men et vedtak kan endre det mens forlengelsen venter.
 * Forlengelsen innvilges fra dagen etter, til ny sluttdato.
 *
 * Deltakelsen slik den er registrert nå, hentes fra [saksopplysninger], slik at det er de samme opplysningene beslutter ser.
 * Endringer som har kommet etter at forlengelsen ble opprettet, fanges dermed opp her.
 * Startdatoen må være uendret fra det gjeldende vedtaket, siden en forlengelse bare utvider perioden.
 *
 * Deltakelsesmengden må også være uendret, og antall dager per meldeperiode videreføres fra det gjeldende vedtaket.
 * Antall dager per meldeperiode er felles for alle deltakelsene i en periode, så det videreføres bare når deltakelsen var eneste deltakelse på siste innvilgede dag.
 * En endret deltakelsesmengde overlates til saksbehandler, siden vi ikke vet fra hvilken dato den gjelder.
 * Den kan derfor også gjelde deler av perioden som allerede er innvilget, og da må den perioden omgjøres.
 * Barnetillegget videreføres fra det gjeldende vedtaket, se [utledBarnetilleggForForlengelse].
 *
 * Vurderingen er bevisst konservativ, og alt som ikke er entydig overlates til saksbehandler.
 *
 * @param saksopplysninger Saksopplysningene til revurderingen, hentet på nytt før vurderingen.
 */
fun Sak.utledAutomatiskForlengelse(
    tiltaksdeltakerId: TiltaksdeltakerId,
    saksopplysninger: Saksopplysninger,
): Either<NonEmptyList<ManueltBehandlesGrunn>, AutomatiskForlengelse> {
    val grunner = mutableListOf<ManueltBehandlesGrunn>()

    val gjeldende = rammevedtaksliste.innvilgetTidslinje.perioderMedVerdi
        .filter { (vedtak, periode) ->
            vedtak.innvilgelsesperioder?.periodisering?.hentVerdiForDag(periode.tilOgMed)?.innvilgerTiltaksdeltakelse(tiltaksdeltakerId) == true
        }
        .maxByOrNull { it.periode.tilOgMed }
    if (gjeldende == null) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_FANT_IKKE_GJELDENDE_VEDTAK)
    }
    val tidligereInnvilget = gjeldende?.let { (vedtak, periode) ->
        vedtak.innvilgelsesperioder!!.periodisering.hentVerdiForDag(periode.tilOgMed)!!
    }
    val tidligereDeltakelse = tidligereInnvilget?.hentTiltaksdeltakelse(tiltaksdeltakerId)

    // Antall dager per meldeperiode er felles for alle deltakelsene i perioden, så vi vet ikke hvor mange av dagene som gjaldt denne.
    if (tidligereInnvilget != null && tidligereInnvilget.tiltaksdeltakelser.size > 1) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_FLERE_TILTAK_I_GJELDENDE_VEDTAK)
    }

    // Er slutten av innvilgelsen erstattet av et senere vedtak, er vedtaket stanset, opphørt eller omgjort.
    val erStansetEllerOpphørt = gjeldende != null && gjeldende.periode.tilOgMed != gjeldende.verdi.innvilgelsesperioder!!.tilOgMed
    if (erStansetEllerOpphørt) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_VEDTAKET_ER_STANSET_ELLER_OPPHORT)
    }
    // Er vedtaket stanset eller opphørt, slutter innvilgelsen alltid før deltakelsen, og det er ikke en egen grunn.
    val slutterFørDeltakelsen = gjeldende != null && !erStansetEllerOpphørt && tidligereDeltakelse!!.periode.tilOgMed != gjeldende.periode.tilOgMed
    if (slutterFørDeltakelsen) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_INNVILGELSEN_SLUTTER_FOR_DELTAKELSEN)
    }
    // Forlengelsen innvilges fra dagen etter, så den kan bare utledes når innvilgelsen gikk helt frem til deltakelsens tidligere sluttdato.
    val sisteInnvilgedeDag = gjeldende?.periode?.tilOgMed?.takeUnless { erStansetEllerOpphørt || slutterFørDeltakelsen }

    val nåtilstand = saksopplysninger.getTiltaksdeltakelse(tiltaksdeltakerId)
    if (nåtilstand == null) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_FANT_IKKE_TILTAKSDELTAKELSE)
    }

    if (nåtilstand != null && !nåtilstand.deltakelseStatus.deltarEllerHarDeltatt()) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_DELTAKELSEN_HAR_UGYLDIG_STATUS)
    }

    if (nåtilstand != null && !nåtilstand.rettPåTiltakspenger) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_TILTAKET_GIR_IKKE_RETT)
    }

    val nySluttdato = nåtilstand?.periode?.tilOgMed
    if (nåtilstand != null && nySluttdato == null) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_DELTAKELSEN_MANGLER_SLUTTDATO)
    }

    if (sisteInnvilgedeDag != null && nySluttdato != null && !nySluttdato.isAfter(sisteInnvilgedeDag)) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_SLUTTDATO_ER_IKKE_ETTER_INNVILGELSEN)
    }

    if (tidligereDeltakelse != null && nåtilstand != null && nåtilstand.periode.fraOgMed != tidligereDeltakelse.periode.fraOgMed) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_STARTDATO)
    }

    if (tidligereDeltakelse != null && nåtilstand != null &&
        !tidligereDeltakelse.tilDeltakelsestilstand().harSammeDeltakelsesmengde(nåtilstand.tilDeltakelsestilstand())
    ) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_ENDRET_DELTAKELSESMENGDE)
    }

    val innvilgelsesperiode = if (sisteInnvilgedeDag != null && nySluttdato != null && nySluttdato.isAfter(sisteInnvilgedeDag)) {
        sisteInnvilgedeDag.plusDays(1) til nySluttdato
    } else {
        null
    }

    // En stans eller et opphør av andre tiltaksdeltakelser hindrer ikke forlengelsen.
    if (innvilgelsesperiode != null && !rammevedtaksliste.forlengelsenKanDekke(gjeldende!!.verdi, innvilgelsesperiode)) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_OVERLAPPER_ANDRE_VEDTAK)
    }

    if (innvilgelsesperiode != null && saksopplysninger.harOverlappendeTiltaksdeltakelse(tiltaksdeltakerId, innvilgelsesperiode)) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_OVERLAPPENDE_TILTAK)
    }

    if (innvilgelsesperiode != null && saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(innvilgelsesperiode.medPaddingForAndreYtelser())) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_ANDRE_YTELSER)
    }

    if (innvilgelsesperiode != null && saksopplysninger.harTiltakspengevedtakFraArenaSomOverlapper(innvilgelsesperiode.medPaddingForAndreYtelser())) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_VEDTAK_I_ARENA)
    }

    if (innvilgelsesperiode != null && saksopplysninger.harDagpengerSomOverlapper(innvilgelsesperiode.medPaddingForAndreYtelser())) {
        grunner.add(ManueltBehandlesGrunn.FORLENGELSE_DAGPENGER)
    }

    val antallBarnIVedtaket = sisteInnvilgedeDag?.let { rammevedtaksliste.barnetilleggsperioder.hentVerdiForDag(it) } ?: AntallBarn.ZERO
    val barnetillegg = innvilgelsesperiode?.let {
        utledBarnetilleggForForlengelse(
            tiltaksdeltakerIder = nonEmptyListOf(tiltaksdeltakerId),
            sisteInnvilgedeDag = sisteInnvilgedeDag!!,
            innvilgelsesperioder = nonEmptyListOf(it),
        ).onLeft { grunn -> grunner.add(grunn) }.getOrNull()
    }

    grunner.toNonEmptyListOrNull()?.let { return it.left() }

    // Uten grunner til manuell behandling er alle verdiene utledet.
    val antallBarn = barnetillegg!!.periodisering(nonEmptyListOf(innvilgelsesperiode)) as SammenhengendePeriodisering
    return AutomatiskForlengelse(
        innvilgelsesperiode = innvilgelsesperiode,
        antallDagerPerMeldeperiode = tidligereInnvilget!!.antallDagerPerMeldeperiode,
        barnetillegg = barnetillegg,
        tiltaksdeltakerId = tiltaksdeltakerId,
        begrunnelse = lagBegrunnelse(
            nySluttdato = nySluttdato!!,
            antallBarnIVedtaket = antallBarnIVedtaket,
            antallBarn = antallBarn,
        ),
        fritekstTilVedtaksbrev = lagFritekstTilVedtaksbrev(
            sisteInnvilgedeDag = sisteInnvilgedeDag!!,
            antallBarnIVedtaket = antallBarnIVedtaket,
            antallBarn = antallBarn,
        ),
    ).right()
}

/**
 * Begrunnelsen for vilkårsvurderingen.
 * Barnetillegget begrunnes i eget felt, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.lagBegrunnelseBarnetillegg], bortsett fra når det faller helt bort.
 */
private fun lagBegrunnelse(
    nySluttdato: LocalDate,
    antallBarnIVedtaket: AntallBarn,
    antallBarn: SammenhengendePeriodisering<AntallBarn>,
): Begrunnelse {
    val barnetilleggFallerBort = if (antallBarnIVedtaket != AntallBarn.ZERO && antallBarn.inneholderKun(AntallBarn.ZERO)) {
        "\nBarnetillegget for ${antallBarnIVedtaket.value} barn i det gjeldende vedtaket faller bort, fordi barna har fylt 16 år."
    } else {
        ""
    }
    return Begrunnelse.create(
        "Automatisk behandlet.\n" +
            "Tiltaksdeltakelsen er forlenget til ${nySluttdato.format(norskDatoFormatter)}." +
            barnetilleggFallerBort,
    )!!
}

/**
 * Teksten til bruker i vedtaksbrevet.
 * Nevner barnetillegg når forlengelsen har barnetillegg.
 *
 * Fyller barn 16 år i forlengelsen, forklares det at barnetillegget stopper for dem, se [BarnSomFyller16].
 * Hadde vedtaket barnetillegg for bare ett barn, oppgis i stedet siste dag med barnetillegg.
 * Det er siste innvilgede dag i det gjeldende vedtaket dersom barnet fyller 16 år dagen etter.
 * Forlengelsesbrevet i pdfgenrs har de samme tekstene.
 */
private fun lagFritekstTilVedtaksbrev(
    sisteInnvilgedeDag: LocalDate,
    antallBarnIVedtaket: AntallBarn,
    antallBarn: SammenhengendePeriodisering<AntallBarn>,
): FritekstTilVedtaksbrev {
    val harBarnetillegg = !antallBarn.inneholderKun(AntallBarn.ZERO)
    val forlengelse = "Tiltaket ditt er forlenget. " +
        "Vi forlenger derfor vedtaket ditt om tiltakspenger${if (harBarnetillegg) " og barnetillegg" else ""}."
    val barnFyller16 = BarnSomFyller16.utled(
        sisteInnvilgedeDag = sisteInnvilgedeDag,
        antallBarnIVedtaket = antallBarnIVedtaket,
        antallBarn = antallBarn,
    )?.let { barn ->
        when {
            barn.antallBarnIVedtaket == 1 ->
                "Du er innvilget barnetillegg til og med ${barn.sisteDagMedBarnetillegg.format(norskDatoFormatter)} " +
                    "fordi du ikke har rett til barnetillegg for barn over 16 år. " +
                    "Vi viser til forskriften om tiltakspenger § 3."

            barn.antall == 1 ->
                "Barnetillegg gis for hvert barn under 16 år. " +
                    "Ett av dine barn fyller 16 år i tiltaksperioden. " +
                    "Barnetillegget for dette barnet vil derfor stoppe fra den dagen barnet ditt fyller 16 år. " +
                    "Vi viser til forskriften om tiltakspenger § 3."

            else ->
                "Barnetillegg gis for hvert barn under 16 år. " +
                    "${barn.antall.tilTallord()} av dine barn fyller 16 år i tiltaksperioden. " +
                    "Barnetillegget for disse barna vil derfor stoppe fra den dagen hvert av barna fyller 16 år. " +
                    "Vi viser til forskriften om tiltakspenger § 3."
        }
    }
    return FritekstTilVedtaksbrev.create(listOfNotNull(forlengelse, barnFyller16).joinToString("\n\n"))!!
}

private fun Int.tilTallord(): String = listOf("Null", "Ett", "To", "Tre", "Fire", "Fem", "Seks", "Sju", "Åtte", "Ni", "Ti").getOrNull(this) ?: toString()
