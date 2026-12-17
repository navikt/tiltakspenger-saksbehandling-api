package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb

import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.Periodisering
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskOmgjøring.finnOmgjøringsperiodeVedAvkortetSluttdato
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forTiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Rammebehandlingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.Endret
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.EndretMedÅpenUbestemtRevurdering
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.IngenEndring
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak
import no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv
import java.time.Clock
import java.time.LocalDate

/**
 * Sammenligner nå-tilstanden fra tiltakshistorikk med deltakelsen slik den er innvilget i de gjeldende vedtakene på saken, og tolker forskjellen til ett utfall.
 * Hvert felt sammenlignes med det gjeldende vedtaket som styrer den delen av tidslinjen feltet påvirker, se [GjeldendeInnvilgelse].
 * Kun endringer som kan påvirke retten i de gjeldende vedtakene regnes som relevante.
 * Endringen vurderes også opp mot hvilken revurdering som kan opprettes automatisk, se [vurderAutomatiskRevurdering].
 *
 * Åpne manuelle behandlinger med deltakelsen tas med som kjent tilstand, se [deltakelseISisteÅpneManuelleBehandling].
 * Kjenner den nyeste av dem allerede nå-tilstanden, er endringen fanget opp der, og det gis [VurdertTiltaksdeltakerEndring.IngenEndring].
 * Er deltakelsen ikke innvilget i noe gjeldende vedtak, sammenlignes nå-tilstanden med den åpne behandlingen i stedet, og endringen følges ikke opp automatisk.
 * Har endringen allerede gitt en automatisk revurdering som ennå ikke er behandlet, gis [VurdertTiltaksdeltakerEndring.IngenEndring], se [harUbehandletAutomatiskRevurdering].
 * Har saken en åpen ubestemt revurdering, gis en relevant endring som [VurdertTiltaksdeltakerEndring.EndretMedÅpenUbestemtRevurdering], se [vurderMotÅpenUbestemtRevurdering].
 *
 * Gir [VurdertTiltaksdeltakerEndring.IngenEndring] dersom deltakelsen verken er innvilget i noe gjeldende vedtak eller er med i en åpen manuell behandling, eller dersom ingenting relevant er endret.
 * Det gjelder også når deltakelsen har vært innvilget, men er stanset, opphørt eller erstattet av en annen deltakelse i alle periodene.
 */
fun Sak.finnEndringerForDeltakelse(
    tiltaksdeltakerId: TiltaksdeltakerId,
    oppdatertDeltakelse: Tiltaksdeltakelse.GirRett,
    clock: Clock,
): VurdertTiltaksdeltakerEndring {
    if (harUbehandletAutomatiskRevurdering(tiltaksdeltakerId)) {
        return IngenEndring
    }

    return vurderMotÅpenUbestemtRevurdering(
        vurdering = vurderMotGjeldendeVedtak(tiltaksdeltakerId, oppdatertDeltakelse, clock),
        tiltaksdeltakerId = tiltaksdeltakerId,
    )
}

private fun Sak.vurderMotGjeldendeVedtak(
    tiltaksdeltakerId: TiltaksdeltakerId,
    oppdatertDeltakelse: Tiltaksdeltakelse.GirRett,
    clock: Clock,
): VurdertTiltaksdeltakerEndring {
    val iDag = LocalDate.now(clock)
    val oppdatertTilstand = oppdatertDeltakelse.tilDeltakelsestilstand(clock)

    val endringMotÅpenBehandling = deltakelseISisteÅpneManuelleBehandling(tiltaksdeltakerId)
        ?.let {
            it.tilDeltakelsestilstand().finnEndringer(oppdatertTilstand, clock)
                ?: return IngenEndring
        }

    val gjeldendeVedtak = gjeldendeVedtakForDeltakelse(tiltaksdeltakerId)

    val gjeldendeInnvilgelse = gjeldendeVedtak.tilGjeldendeInnvilgelse(iDag)
        ?: return endringMotÅpenBehandling?.let { Endret(endring = it, automatiskRevurdering = null) } ?: IngenEndring

    val endring = gjeldendeInnvilgelse.finnEndringer(oppdatertTilstand, iDag)
        ?: endringMotÅpenBehandling
        ?: return IngenEndring

    return Endret(
        endring = endring,
        automatiskRevurdering = vurderAutomatiskRevurdering(
            tiltaksdeltakerId,
            endring,
            oppdatertTilstand,
            gjeldendeInnvilgelse,
            iDag,
        ),
    )
}

/**
 * Om saken har en revurdering under automatisk behandling som er opprettet automatisk for en endring i deltakelsen.
 * Revurderingen henter nå-tilstanden på nytt når den behandles, og fanger da opp senere endringer selv.
 * Uten dette ville endringen blitt sammenlignet med gjeldende vedtak på nytt, uten å ta hensyn til revurderingen.
 */
private fun Sak.harUbehandletAutomatiskRevurdering(tiltaksdeltakerId: TiltaksdeltakerId): Boolean =
    rammebehandlinger.åpneBehandlinger.any {
        it is Revurdering && it.erUnderAutomatiskBehandling && it.automatiskOpprettetGrunn?.tiltaksdeltakerId == tiltaksdeltakerId
    }

/**
 * Har saken en åpen ubestemt revurdering, se [Revurderingsresultat.Ubestemt], skal saksbehandler ta stilling til hele saken i den.
 * En relevant endring gir da ingen ny revurdering, men legges til som en ny grunn i den åpne revurderingen.
 * Er endringen den samme som den sist tillagte grunnen for deltakelsen, er den allerede fanget opp, og det gis [VurdertTiltaksdeltakerEndring.IngenEndring].
 * En deltakelse som er avsluttet som forventet krever ingen oppfølging, og legges ikke til.
 */
private fun Sak.vurderMotÅpenUbestemtRevurdering(
    vurdering: VurdertTiltaksdeltakerEndring,
    tiltaksdeltakerId: TiltaksdeltakerId,
): VurdertTiltaksdeltakerEndring {
    val ubestemtRevurdering = rammebehandlinger.åpneBehandlinger
        .filterIsInstance<Revurdering>()
        .firstOrNull { it.resultat is Revurderingsresultat.Ubestemt }
        ?: return vurdering

    return when (vurdering) {
        IngenEndring, is EndretMedÅpenUbestemtRevurdering -> vurdering

        is Endret -> when {
            vurdering.endring is TiltaksdeltakerEndring.AvsluttetSomForventet -> vurdering
            ubestemtRevurdering.automatiskOpprettedeGrunner!!.sisteFor(tiltaksdeltakerId)?.endring == vurdering.endring -> IngenEndring
            else -> EndretMedÅpenUbestemtRevurdering(endring = vurdering.endring, revurdering = ubestemtRevurdering)
        }
    }
}

/**
 * Tilstanden deltakelsen har i den sist endrede åpne behandlingen som har den med i saksopplysningene.
 * Behandlinger under automatisk behandling tas ikke med, siden de vurderes på nytt når de vekkes.
 */
private fun Sak.deltakelseISisteÅpneManuelleBehandling(tiltaksdeltakerId: TiltaksdeltakerId): TiltaksdeltakelseIntern? =
    rammebehandlinger.åpneBehandlinger
        .filter { !it.erUnderAutomatiskBehandling }
        .mapNotNull { behandling ->
            behandling.getTiltaksdeltakelse(tiltaksdeltakerId)?.let { behandling.sistEndret to it }
        }
        .maxByOrNull { (sistEndret) -> sistEndret }
        ?.second

/**
 * @param deltakelse Tilstanden deltakelsen sist ble innvilget med i perioden.
 * @param gjeldendeVedtak Vedtaket som gjelder for perioden i dag.
 * Kan være en innvilgelse av denne eller en annen deltakelse, en stans eller et opphør.
 * @param erInnvilgetIGjeldendeVedtak Om det gjeldende vedtaket innvilger denne deltakelsen i perioden.
 * Er den true, er [deltakelse] tilstanden fra det gjeldende vedtaket, siden det er det nyeste vedtaket for perioden.
 */
private data class VedtakForDeltakelse(
    val deltakelse: Deltakelsestilstand,
    val gjeldendeVedtak: Rammevedtak,
    val erInnvilgetIGjeldendeVedtak: Boolean,
)

/**
 * Nåtilstanden for vedtakene i alle perioder der deltakelsen er eller har vært innvilget.
 * Periodene er unionen av innvilgelsesperiodene der deltakelsen er valgt, på tvers av alle innvilgelsesvedtak, også de som senere er omgjort, stanset eller opphørt.
 * Gjeldende vedtak hentes fra vedtakstidslinjen, som ikke inkluderer avslag.
 * Periodene deles opp slik at hver periode enten er innvilget for deltakelsen i det gjeldende vedtaket, eller ikke.
 * Gir en tom periodisering dersom deltakelsen aldri har vært innvilget.
 *
 * Perioder som er innvilget som [no.nav.tiltakspenger.saksbehandling.behandling.domene.reversertOpphør.ReversertOpphør] regnes som ikke innvilget, siden de ikke er innvilget med gyldig tiltaksdeltakelse.
 * En endring i deltakelsen gir derfor aldri en automatisk revurdering av et reversert opphør.
 */
private fun Sak.gjeldendeVedtakForDeltakelse(tiltaksdeltakerId: TiltaksdeltakerId): Periodisering<VedtakForDeltakelse> {
    // Vedtakslisten er sortert på opprettet, så den sist innvilgede tilstanden vinner der periodene overlapper.
    val sistInnvilgetDeltakelse: Periodisering<TiltaksdeltakelseIntern> =
        rammevedtaksliste
            .filter { it.rammebehandlingsresultat is Rammebehandlingsresultat.Innvilgelse }
            .flatMap { vedtak ->
                vedtak.innvilgetMedGyldigTiltaksdeltakelse(tiltaksdeltakerId).perioderMedVerdi
            }
            .fold(Periodisering.empty<TiltaksdeltakelseIntern>() as Periodisering<TiltaksdeltakelseIntern>) { tidslinje, (deltakelse, periode) ->
                tidslinje.setVerdiForDelperiode(deltakelse, periode)
            }

    return sistInnvilgetDeltakelse.flatMap { (deltakelse, periode) ->
        rammevedtaksliste.tidslinje.krymp(periode).perioderMedVerdi.flatMap { (gjeldendeVedtak, vedtaksperiode) ->
            val innvilgetForDeltakelse = gjeldendeVedtak.innvilgetMedGyldigTiltaksdeltakelse(tiltaksdeltakerId)
                .krymp(vedtaksperiode)
                .perioder
            val ikkeInnvilgetForDeltakelse = vedtaksperiode.trekkFra(innvilgetForDeltakelse)

            fun vedtakForDeltakelse(erInnvilget: Boolean) = VedtakForDeltakelse(
                deltakelse = deltakelse.tilDeltakelsestilstand(),
                gjeldendeVedtak = gjeldendeVedtak,
                erInnvilgetIGjeldendeVedtak = erInnvilget,
            )

            innvilgetForDeltakelse.map { PeriodeMedVerdi(vedtakForDeltakelse(true), it) }
                .plus(
                    ikkeInnvilgetForDeltakelse.map { PeriodeMedVerdi(vedtakForDeltakelse(false), it) },
                )
                .sortedBy { it.periode.fraOgMed }
        }
    }
}

/** Periodene vedtaket innvilger for tiltaksdeltakelsen med [tiltaksdeltakerId], uten periodene som er innvilget som [no.nav.tiltakspenger.saksbehandling.behandling.domene.reversertOpphør.ReversertOpphør]. */
private fun Rammevedtak.innvilgetMedGyldigTiltaksdeltakelse(tiltaksdeltakerId: TiltaksdeltakerId): Periodisering<TiltaksdeltakelseIntern> =
    innvilgelsesperioder
        ?.periodisering
        ?.filterNot { verdi, _ -> verdi.erReversertOpphør }
        ?.forTiltaksdeltakelse(tiltaksdeltakerId)
        ?: Periodisering.empty()

/**
 * Det endringene i deltakelsen sammenlignes med, utledet fra periodene der deltakelsen er innvilget i gjeldende vedtak.
 * @param innvilgedePerioder Periodene deltakelsen er innvilget i gjeldende vedtak, sortert og ikke tom.
 * @param perioderForDeltakelsesmengde Periodene deltakelsesmengden sammenlignes med.
 * Det er de innvilgede periodene fra og med i dag.
 * Er alle periodene passert, er det den siste innvilgede perioden, med mindre slutten er avsluttet av et vedtak.
 * @param sluttenErAvsluttetAvVedtak Den siste dagen deltakelsen har vært innvilget er stanset, opphørt eller innvilget for en annen deltakelse.
 * Saken har da allerede tatt stilling til slutten av deltakelsen, og en ny status eller en forlengelse er ikke lenger relevant.
 */
private data class GjeldendeInnvilgelse(
    val innvilgedePerioder: List<PeriodeMedVerdi<VedtakForDeltakelse>>,
    val perioderForDeltakelsesmengde: List<PeriodeMedVerdi<VedtakForDeltakelse>>,
    val sluttenErAvsluttetAvVedtak: Boolean,
) {
    val førsteInnvilgedeDag: LocalDate = innvilgedePerioder.first().periode.fraOgMed
    val sisteInnvilgedeDag: LocalDate = innvilgedePerioder.last().periode.tilOgMed

    /** Tilstanden fra vedtaket som innvilger [førsteInnvilgedeDag], som en tidligere startdato sammenlignes med. */
    val tilstandVedStart: Deltakelsestilstand = innvilgedePerioder.first().verdi.deltakelse

    /** Tilstanden fra vedtaket som innvilger [sisteInnvilgedeDag], som sluttdato og status sammenlignes med. */
    val tilstandVedSlutt: Deltakelsestilstand = innvilgedePerioder.last().verdi.deltakelse

    val tilstanderForDeltakelsesmengde: List<Deltakelsestilstand> =
        perioderForDeltakelsesmengde.map { it.verdi.deltakelse }.distinct()

    /**
     * Sann når innvilgelsen gikk helt frem til sluttdatoen deltakelsen hadde da den ble innvilget.
     * Ellers er dagene mellom siste innvilgede dag og den tidligere sluttdatoen ikke innvilget, og det må saksbehandler ta stilling til før deltakelsen forlenges.
     */
    val erInnvilgetTilDeltakelsensSluttdato: Boolean = sisteInnvilgedeDag == tilstandVedSlutt.deltakelseTilOgMed

    val vedtakVedStart: Rammevedtak = innvilgedePerioder.first().verdi.gjeldendeVedtak
    val vedtakVedSlutt: Rammevedtak = innvilgedePerioder.last().verdi.gjeldendeVedtak
    val vedtakForDeltakelsesmengde: Set<Rammevedtak> =
        perioderForDeltakelsesmengde.map { it.verdi.gjeldendeVedtak }.toSet()

    /** De gjeldende vedtakene som innvilger deltakelsen i deler av [periode]. */
    fun vedtakSomInnvilger(periode: Periode): Set<Rammevedtak> =
        innvilgedePerioder.filter { it.periode.overlapperMed(periode) }.map { it.verdi.gjeldendeVedtak }.toSet()
}

/** Gir null dersom deltakelsen ikke er innvilget i noe gjeldende vedtak. */
private fun Periodisering<VedtakForDeltakelse>.tilGjeldendeInnvilgelse(iDag: LocalDate): GjeldendeInnvilgelse? {
    val innvilget = perioderMedVerdi.filter { it.verdi.erInnvilgetIGjeldendeVedtak }.ifEmpty { return null }
    val sluttenErAvsluttetAvVedtak = !perioderMedVerdi.last().verdi.erInnvilgetIGjeldendeVedtak
    val innvilgetFremover = innvilget.filter { !it.periode.tilOgMed.isBefore(iDag) }

    return GjeldendeInnvilgelse(
        innvilgedePerioder = innvilget,
        perioderForDeltakelsesmengde = when {
            innvilgetFremover.isNotEmpty() -> innvilgetFremover
            sluttenErAvsluttetAvVedtak -> emptyList()
            else -> listOf(innvilget.last())
        },
        sluttenErAvsluttetAvVedtak = sluttenErAvsluttetAvVedtak,
    )
}

/**
 * Tolker endringene mellom nå-tilstanden fra tiltakshistorikk og de gjeldende vedtakene.
 * Utfallene prioriteres i rekkefølgen avsluttet som forventet, avkortet, avbrutt, ikke aktuell, forlengelse og andre endringer.
 *
 * Startdatoen er relevant dersom deltakelsen nå starter etter første innvilgede dag, eller tidligere enn da den ble innvilget.
 * Sluttdatoen er relevant dersom deltakelsen nå slutter før siste innvilgede dag, eller slutter senere enn da den ble innvilget.
 * En endret start- eller sluttdato som ikke berører de innvilgede periodene er altså ikke relevant.
 * Avsluttet som forventet gis bare når statusen er den eneste relevante endringen.
 * Avkortet gis bare når sluttdatoen er den eneste relevante endringen ved siden av statusen, og deltakelsen har status deltar.
 * Det gjelder også når ny sluttdato er passert.
 * Et avbrudd gis bare når startdatoen og deltakelsesmengden er uendret.
 * Ellers gis andre endringer, slik at de andre endringene ikke går tapt i en stans eller et opphør.
 */
private fun GjeldendeInnvilgelse.finnEndringer(
    oppdatertDeltakelse: Deltakelsestilstand,
    iDag: LocalDate,
): TiltaksdeltakerEndring? {
    val nyStartdato = oppdatertDeltakelse.deltakelseFraOgMed
    val nySluttdato = oppdatertDeltakelse.deltakelseTilOgMed
    val nyStatus = oppdatertDeltakelse.deltakelseStatus

    val innvilgetFørStartdato = nyStartdato != null && nyStartdato.isAfter(førsteInnvilgedeDag)
    val starterTidligere = nyStartdato != null &&
        tilstandVedStart.deltakelseFraOgMed?.let { nyStartdato.isBefore(it) } == true
    val innvilgetEtterSluttdato = nySluttdato != null && nySluttdato.isBefore(sisteInnvilgedeDag)
    // En null sluttdato i nå-tilstanden betyr en åpen deltakelse, som regnes som senere enn enhver sluttdato.
    val slutterSenere = !sluttenErAvsluttetAvVedtak &&
        tilstandVedSlutt.deltakelseTilOgMed?.let { nySluttdato == null || nySluttdato.isAfter(it) } == true

    val endretStartdato = innvilgetFørStartdato || starterTidligere
    val endretSluttdato = innvilgetEtterSluttdato || slutterSenere
    val endretStatus = !sluttenErAvsluttetAvVedtak && !tilstandVedSlutt.harSammeStatus(oppdatertDeltakelse)
    val endretDeltakelsesmengde = tilstanderForDeltakelsesmengde
        .firstOrNull { !it.harSammeDeltakelsesmengde(oppdatertDeltakelse) }
        ?.endretDeltakelsesmengde(oppdatertDeltakelse)

    val sluttdatoErPassert = nySluttdato != null && !nySluttdato.isAfter(iDag)
    val erAvbrudd = (endretStatus && nyStatus == TiltakDeltakerstatus.Avbrutt) || (innvilgetEtterSluttdato && sluttdatoErPassert)

    return when {
        !endretStartdato && !endretSluttdato && !endretStatus && endretDeltakelsesmengde == null -> null

        endretStatus &&
            (nyStatus == TiltakDeltakerstatus.HarSluttet || nyStatus == TiltakDeltakerstatus.Fullført) &&
            sluttdatoErPassert &&
            !endretStartdato &&
            !endretSluttdato &&
            endretDeltakelsesmengde == null -> TiltaksdeltakerEndring.AvsluttetSomForventet

        innvilgetEtterSluttdato &&
            nySluttdato != null &&
            nyStatus == TiltakDeltakerstatus.Deltar &&
            !endretStartdato &&
            endretDeltakelsesmengde == null -> TiltaksdeltakerEndring.Avkortet(nySluttdato)

        erAvbrudd && !endretStartdato && endretDeltakelsesmengde == null -> TiltaksdeltakerEndring.AvbruttDeltakelse

        erAvbrudd -> andreEndringer(oppdatertDeltakelse, endretStartdato, endretSluttdato, endretStatus, endretDeltakelsesmengde)

        endretStatus && nyStatus == TiltakDeltakerstatus.IkkeAktuell -> TiltaksdeltakerEndring.IkkeAktuellDeltakelse

        slutterSenere && nySluttdato != null && !endretStartdato -> TiltaksdeltakerEndring.Forlengelse(
            nySluttdato = nySluttdato,
            endretDeltakelsesmengde = endretDeltakelsesmengde,
        )

        else -> andreEndringer(oppdatertDeltakelse, endretStartdato, endretSluttdato, endretStatus, endretDeltakelsesmengde)
    }
}

private fun andreEndringer(
    oppdatertDeltakelse: Deltakelsestilstand,
    endretStartdato: Boolean,
    endretSluttdato: Boolean,
    endretStatus: Boolean,
    endretDeltakelsesmengde: TiltaksdeltakerEndring.EndretDeltakelsesmengde?,
) = TiltaksdeltakerEndring.AndreEndringer(
    endretDeltakelsesmengde = endretDeltakelsesmengde,
    endretStartdato = if (endretStartdato) TiltaksdeltakerEndring.EndretStartdato(oppdatertDeltakelse.deltakelseFraOgMed) else null,
    endretSluttdato = if (endretSluttdato) TiltaksdeltakerEndring.EndretSluttdato(oppdatertDeltakelse.deltakelseTilOgMed) else null,
    endretStatus = if (endretStatus) TiltaksdeltakerEndring.EndretStatus(oppdatertDeltakelse.deltakelseStatus) else null,
)

/**
 * Vurderer hvilken revurdering som skal opprettes automatisk for endringen, eller null dersom endringen ikke skal følges opp.
 * Har saken åpne behandlinger, følges endringen ikke opp, siden saksbehandler da allerede ser på saken.
 * En åpen ubestemt revurdering får likevel endringen som ny grunn, se [vurderMotÅpenUbestemtRevurdering].
 * Saken har alltid et førstegangsvedtak her, siden deltakelsen er innvilget i et gjeldende vedtak, men det sjekkes likevel før en revurdering opprettes.
 *
 * - Avbrudd gir stans eller opphør, så lenge deltakelsen er innvilget etter avbruddet og ingen andre deltakelser er innvilget etter avbruddet.
 * Avbruddet kan gjelde tilbake i tid, også i en innvilgelse som er passert.
 * Er andre deltakelser innvilget etter avbruddet, vurderes omgjøring i stedet, siden en stans også ville stanset dem.
 * Er ingen dager innvilget etter avbruddet, gir det en ubestemt revurdering.
 * En stans behandles automatisk etter at den er opprettet, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskStans.utledAutomatiskStans].
 * Har oppdragssystemet allerede utbetalt for mange dager etter avbruddet, opprettes et opphør i stedet, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskStans.vurderOpphørIStedenforStans].
 * Opphøret kan omgjøre flere vedtak.
 * - Avkortet sluttdato gir omgjøring av vedtakene, slik at deltakelsen er innvilget til og med ny sluttdato og resten av vedtaksperioden opphøres.
 * Er ny sluttdato innvilget i et tidligere vedtak enn de avkortede dagene, omgjøres både det og de senere vedtakene, se [finnOmgjøringsperiodeVedAvkortetSluttdato].
 * Omgjøringen behandles automatisk etter at den er opprettet, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskOmgjøring.utledAutomatiskOmgjøringAvSluttdato].
 * Kan den ikke behandles automatisk, vurderes en passert sluttdato som et avbrudd, og ellers en vanlig omgjøring som for endret sluttdato.
 * - Forlengelse gir en forlengelse av vedtaket som innvilger deltakelsens siste innvilgede dag, dersom ny sluttdato er etter siste dag med rett på saken og vedtaket kan forlenges.
 * Innvilgelsen må også ha gått helt frem til deltakelsens tidligere sluttdato, se [GjeldendeInnvilgelse.erInnvilgetTilDeltakelsensSluttdato].
 * Ellers gir den en ubestemt revurdering, også når deltakelsesmengden er endret samtidig.
 * Vedtaket kan for eksempel ikke forlenges når det er stanset eller opphørt, se [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv].
 * En stans eller et opphør av andre deltakelser hindrer ikke forlengelsen, se [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelsenKanDekke].
 * Forlengelsen behandles automatisk etter at den er opprettet, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskForlengelse.utledAutomatiskForlengelse].
 * - Endret startdato, sluttdato eller deltakelsesmengde gir omgjøring.
 * Det gjelder også et avbrudd med endret startdato eller deltakelsesmengde, og da berøres også vedtakene som innvilger dagene fra avbruddet.
 * - Ren statusendring gir også omgjøring.
 * - Ikke aktuell gir en ubestemt revurdering, der saksbehandler velger typen revurdering.
 * - Tiltak som fratar rett gir også en ubestemt revurdering, men vurderes ikke her, se [vurderTiltakSomFratarRett].
 * - Avsluttet som forventet følges ikke opp.
 *
 * Bortsett fra ved avkortet sluttdato og opphør etter avbrudd forhåndsutfylles omgjøringen bare når endringen berører nøyaktig ett gjeldende vedtak.
 * Berører den ingen eller flere vedtak, opprettes omgjøringen uten vedtak, og saksbehandler velger selv vedtaksperioden.
 */
private fun Sak.vurderAutomatiskRevurdering(
    tiltaksdeltakerId: TiltaksdeltakerId,
    endring: TiltaksdeltakerEndring,
    oppdatertTilstand: Deltakelsestilstand,
    gjeldendeInnvilgelse: GjeldendeInnvilgelse,
    iDag: LocalDate,
): AutomatiskRevurderingAvEndring? {
    if (!harFørstegangsvedtak || rammebehandlinger.åpneBehandlinger.isNotEmpty()) {
        return null
    }

    return when (endring) {
        is TiltaksdeltakerEndring.AvbruttDeltakelse -> vurderRevurderingForAvbrudd(
            tiltaksdeltakerId,
            oppdatertTilstand,
            gjeldendeInnvilgelse,
            iDag,
        )

        is TiltaksdeltakerEndring.Forlengelse -> {
            val sisteDagSomGirRett = sisteDagSomGirRett
            val vedtakSomForlenges = gjeldendeInnvilgelse.vedtakVedSlutt
            val sluttdatoErEtterRetten = sisteDagSomGirRett == null || endring.nySluttdato.isAfter(sisteDagSomGirRett)
            if (sluttdatoErEtterRetten &&
                gjeldendeInnvilgelse.erInnvilgetTilDeltakelsensSluttdato &&
                rammevedtaksliste.forlengelseAv(vedtakSomForlenges.id) != null
            ) {
                AutomatiskRevurderingAvEndring.Forlengelse(vedtakSomForlenges.id)
            } else {
                AutomatiskRevurderingAvEndring.Ubestemt
            }
        }

        is TiltaksdeltakerEndring.Avkortet ->
            rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(tiltaksdeltakerId, endring.nySluttdato).fold(
                ifLeft = {
                    if (endring.nySluttdato.isAfter(iDag)) {
                        omgjøringAv(gjeldendeInnvilgelse.vedtakBerørtAvSluttdato(endring.nySluttdato))
                    } else {
                        vurderRevurderingForAvbrudd(tiltaksdeltakerId, oppdatertTilstand, gjeldendeInnvilgelse, iDag)
                    }
                },
                ifRight = { AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(it.vedtakVedSluttdato.id) },
            )

        is TiltaksdeltakerEndring.AndreEndringer -> omgjøringAv(gjeldendeInnvilgelse.vedtakBerørtAv(endring, iDag))

        is TiltaksdeltakerEndring.IkkeAktuellDeltakelse,
        is TiltaksdeltakerEndring.HarTiltakSomFratarRett,
        -> AutomatiskRevurderingAvEndring.Ubestemt

        is TiltaksdeltakerEndring.AvsluttetSomForventet -> null
    }
}

/**
 * Avbruddet gjelder fra dagen etter ny sluttdato dersom den er avkortet inn i de innvilgede periodene, og ellers fra i dag.
 * Er ingen dager innvilget fra avbruddet, er det ingenting å stanse eller opphøre, og saksbehandler tar stilling til avbruddet i en ubestemt revurdering.
 * Det gjelder når en innvilgelse som er passert avbrytes uten at sluttdatoen avkortes.
 */
private fun Sak.vurderRevurderingForAvbrudd(
    tiltaksdeltakerId: TiltaksdeltakerId,
    oppdatertTilstand: Deltakelsestilstand,
    gjeldendeInnvilgelse: GjeldendeInnvilgelse,
    iDag: LocalDate,
): AutomatiskRevurderingAvEndring {
    val nySluttdato = oppdatertTilstand.deltakelseTilOgMed
    val avbruttFraOgMed = if (nySluttdato != null && nySluttdato.isBefore(gjeldendeInnvilgelse.sisteInnvilgedeDag)) {
        maxOf(nySluttdato.plusDays(1), gjeldendeInnvilgelse.førsteInnvilgedeDag)
    } else {
        iDag
    }
    if (avbruttFraOgMed.isAfter(gjeldendeInnvilgelse.sisteInnvilgedeDag)) {
        return AutomatiskRevurderingAvEndring.Ubestemt
    }

    val harAndreDeltakelserInnvilgetEtterAvbruddet = rammevedtaksliste.valgteTiltaksdeltakelser.perioderMedVerdi.any {
        !it.periode.tilOgMed.isBefore(avbruttFraOgMed) && it.verdi.any { tiltaksdeltakelse -> tiltaksdeltakelse.internDeltakelseId != tiltaksdeltakerId }
    }

    if (harAndreDeltakelserInnvilgetEtterAvbruddet) {
        return omgjøringAv(
            gjeldendeInnvilgelse.vedtakSomInnvilger(avbruttFraOgMed til gjeldendeInnvilgelse.sisteInnvilgedeDag),
        )
    }

    return AutomatiskRevurderingAvEndring.StansEllerOpphør
}

/**
 * De gjeldende vedtakene som innvilger periodene endret startdato, sluttdato, status eller deltakelsesmengde berører.
 * Et avbrudd uten avkortet sluttdato gjelder fra i dag, og berører vedtakene som innvilger dagene fra i dag.
 */
private fun GjeldendeInnvilgelse.vedtakBerørtAv(
    endring: TiltaksdeltakerEndring.AndreEndringer,
    iDag: LocalDate,
): Set<Rammevedtak> {
    val berørtAvStartdato = endring.endretStartdato?.nyStartdato?.let { nyStartdato ->
        if (nyStartdato.isAfter(førsteInnvilgedeDag)) {
            vedtakSomInnvilger(førsteInnvilgedeDag til minOf(nyStartdato.minusDays(1), sisteInnvilgedeDag))
        } else {
            setOf(vedtakVedStart)
        }
    }.orEmpty()

    val berørtAvSluttdato = endring.endretSluttdato?.let { (nySluttdato) -> vedtakBerørtAvSluttdato(nySluttdato) }.orEmpty()

    val berørtAvDeltakelsesmengde =
        if (endring.endretDeltakelsesmengde != null) vedtakForDeltakelsesmengde else emptySet()

    val erAvbruttUtenAvkortetSluttdato = endring.endretStatus?.nyStatus == TiltakDeltakerstatus.Avbrutt &&
        endring.endretSluttdato?.nySluttdato?.isBefore(sisteInnvilgedeDag) != true
    val berørtAvAvbrudd = if (erAvbruttUtenAvkortetSluttdato && !iDag.isAfter(sisteInnvilgedeDag)) {
        vedtakSomInnvilger(maxOf(iDag, førsteInnvilgedeDag) til sisteInnvilgedeDag)
    } else {
        emptySet()
    }

    return berørtAvStartdato + berørtAvSluttdato + berørtAvDeltakelsesmengde + berørtAvAvbrudd
}

/**
 * En avkortet sluttdato berører vedtakene som innvilger dagene etter den.
 * En senere eller åpen sluttdato berører vedtaket som innvilger slutten av deltakelsen.
 */
private fun GjeldendeInnvilgelse.vedtakBerørtAvSluttdato(nySluttdato: LocalDate?): Set<Rammevedtak> =
    if (nySluttdato != null && nySluttdato.isBefore(sisteInnvilgedeDag)) {
        vedtakSomInnvilger(maxOf(nySluttdato.plusDays(1), førsteInnvilgedeDag) til sisteInnvilgedeDag)
    } else {
        setOf(vedtakVedSlutt)
    }

/** Berøres ingen eller flere vedtak, opprettes omgjøringen uten vedtak, slik at saksbehandler selv tar stilling til hva som skal omgjøres. */
private fun omgjøringAv(berørteVedtak: Set<Rammevedtak>): AutomatiskRevurderingAvEndring.Omgjøring =
    AutomatiskRevurderingAvEndring.Omgjøring(berørteVedtak.singleOrNull()?.id)
