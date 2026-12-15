package no.nav.tiltakspenger.saksbehandling.beregning

import arrow.core.NonEmptyList
import arrow.core.toNonEmptyListOrNull
import arrow.core.toNonEmptyListOrThrow
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.Periodisering
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.TiltakstypeSomGirRett
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.InnvilgelsesperiodeVerdi
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Omgjøringsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Søknadsbehandlingsresultat
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Deltatt.DeltattMedLønnITiltaket
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Deltatt.DeltattUtenLønnITiltaket
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Syk.SykBruker
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Syk.SyktBarn
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Velferd.FraværAnnet
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Velferd.FraværGodkjentAvNav
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Velferd.FraværSterkeVelferdsgrunnerEllerJobbintervju
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeBesvart
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeDeltatt
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeRettTilTiltakspenger
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær.IngenReduksjon
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær.Reduksjon
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær.YtelsenFallerBort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.DELTATT_MED_LØNN_I_TILTAKET
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.DELTATT_UTEN_LØNN_I_TILTAKET
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.FRAVÆR_ANNET
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.FRAVÆR_GODKJENT_AV_NAV
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.FRAVÆR_SYK
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.FRAVÆR_SYKT_BARN
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.IKKE_BESVART
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.IKKE_RETT_TIL_TILTAKSPENGER
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus.IKKE_TILTAKSDAG
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.UtfyltMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandling
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.vedtak.Vedtaksliste
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

private typealias HentAntallBarn = (dato: LocalDate) -> AntallBarn?
private typealias HentInnvilgelse = (dato: LocalDate) -> InnvilgelsesperiodeVerdi?

/**
 * Beregner en eller flere meldeperioder, men kan potensielt påvirke påfølgende meldeperioder ved endring av sykefravær.
 *
 * @param meldeperioderSomBeregnes Dager som saksbehandler eller systemet har fylt ut for en eller flere meldeperioder.
 * Kan være basert på innsendt meldekort, manuell meldekortbehandling eller revurdering over tidligere utbetalte perioder.
 */
private data class BeregnMeldeperioder(
    val beregningKilde: BeregningKilde,
    val hentAntallBarn: HentAntallBarn,
    val hentInnvilgelse: HentInnvilgelse,
    val gjeldendeBeregninger: MeldeperiodeBeregningerVedtatt,
    val meldeperioderSomBeregnes: NonEmptyList<MeldeperiodeSomSkalBeregnes>,
    val meldeperiodebehandlingerTidslinje: Periodisering<Meldeperiodebehandling>,
) {
    private val egenSykeperiode: SykedagerPeriode = SykedagerPeriode()
    private val barnSykeperiode: SykedagerPeriode = SykedagerPeriode()

    init {
        meldeperioderSomBeregnes.zipWithNext().forEach { (a, b) ->
            require(a.fraOgMed < b.fraOgMed) {
                "Oppdaterte meldeperioder som skal beregnes må være sortert - $a og $b oppfyller ikke kriteriene"
            }
        }
    }

    /** Returnerer oppdaterte beregninger for meldeperioder */
    fun beregn(): NonEmptyList<MeldeperiodeBeregning> {
        egenSykeperiode.reset()
        barnSykeperiode.reset()

        val førsteOppdaterteDag = meldeperioderSomBeregnes.first().fraOgMed
        val oppdaterteKjeder = meldeperioderSomBeregnes.map { it.kjedeId }.toSet()

        // Nye meldeperioder som beregnes skal ha presedens over eksisterende meldeperioder i tidslinjen
        val alleMeldeperioder: List<MeldeperiodeSomSkalBeregnes> = meldeperioderSomBeregnes.fold(
            meldeperiodebehandlingerTidslinje.map { it.verdi.tilSkalBeregnes() },
        ) { periodisering, meldeperiodeSomBeregnes ->
            periodisering.setVerdiForDelperiode(meldeperiodeSomBeregnes, meldeperiodeSomBeregnes.periode)
        }.verdier

        val (tidligereMeldeperioder, nyeOgPåfølgendeMeldeperioder) = alleMeldeperioder.partition { it.fraOgMed < førsteOppdaterteDag }

        // Kjør beregning av tidligere meldeperioder for å sette riktig state for sykedager før vi gjør nye beregninger
        tidligereMeldeperioder.forEach { beregnMeldeperiode(it) }

        return nyeOgPåfølgendeMeldeperioder
            .map { meldeperiode ->
                val nyBeregning = beregnMeldeperiode(meldeperiode)

                // Beregning for nye meldeperioder skal alltid inkluderes, selv om det ikke er noen endringer
                if (oppdaterteKjeder.contains(meldeperiode.kjedeId)) {
                    return@map nyBeregning to true
                }

                val harEndringer = nyBeregning.dager != hentGjeldendeBeregningDagerForKjede(meldeperiode.kjedeId)

                nyBeregning to harEndringer
            }
            // Beregninger etter beregningsperioden skal i utgangspunktet kun med dersom de har endringer.
            // Vi ønsker likevel ikke "hull" i beregningene på en behandling.
            // Derfor dropper vi kun beregninger etter siste meldeperiode uten endring.
            .dropLastWhile { (_, harEndringer) -> !harEndringer }
            .map { it.first }
            .toNonEmptyListOrThrow()
    }

    private fun harRett(dato: LocalDate): Boolean {
        return hentInnvilgelse(dato) != null
    }

    private fun hentTiltakstype(dato: LocalDate): TiltakstypeSomGirRett? {
        return hentInnvilgelse(dato)?.førsteTiltakstype
    }

    private fun hentGjeldendeBeregningDagerForKjede(kjedeId: MeldeperiodeKjedeId): NonEmptyList<MeldeperiodeBeregningDag>? {
        return gjeldendeBeregninger.gjeldendeBeregningPerKjede[kjedeId]?.dager
    }

    private fun beregnMeldeperiode(meldeperiode: MeldeperiodeSomSkalBeregnes): MeldeperiodeBeregning {
        return MeldeperiodeBeregning(
            id = BeregningId.random(),
            beregningKilde = beregningKilde,
            kjedeId = meldeperiode.kjedeId,
            meldekortId = meldeperiode.meldekortId,
            dager = meldeperiode.dager.map {
                beregnDag(
                    meldeperiode.meldekortId,
                    it.dato,
                    it.status,
                )
            },
        )
    }

    private fun beregnDag(
        meldekortId: MeldekortId,
        dato: LocalDate,
        status: MeldekortDagStatus,
    ): MeldeperiodeBeregningDag {
        if (!harRett(dato)) {
            return IkkeRettTilTiltakspenger(dato = dato)
        }

        val antallBarn = hentAntallBarn(dato) ?: AntallBarn.ZERO

        val tiltakstype by lazy {
            hentTiltakstype(dato) ?: run {
                throw IllegalStateException(
                    "Fant ingen tiltakstype for dag $dato for meldekort $meldekortId",
                )
            }
        }

        return when (status) {
            DELTATT_UTEN_LØNN_I_TILTAKET -> DeltattUtenLønnITiltaket.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            DELTATT_MED_LØNN_I_TILTAKET -> DeltattMedLønnITiltaket.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            IKKE_TILTAKSDAG -> IkkeDeltatt.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            FRAVÆR_SYK -> SykBruker.create(
                dato = dato,
                tiltakstype = tiltakstype,
                reduksjon = egenSykeperiode.oppdaterOgFinnReduksjon(dato),
                antallBarn = antallBarn,
            )

            FRAVÆR_SYKT_BARN -> SyktBarn.create(
                dato = dato,
                tiltakstype = tiltakstype,
                reduksjon = barnSykeperiode.oppdaterOgFinnReduksjon(dato),
                antallBarn = antallBarn,
            )

            FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU -> FraværSterkeVelferdsgrunnerEllerJobbintervju.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            FRAVÆR_GODKJENT_AV_NAV -> FraværGodkjentAvNav.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            FRAVÆR_ANNET -> FraværAnnet.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            IKKE_BESVART -> IkkeBesvart.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = antallBarn,
            )

            IKKE_RETT_TIL_TILTAKSPENGER -> IkkeRettTilTiltakspenger(dato = dato)
        }
    }
}

/**
 *  Vi utbetaler 100% de første 3 dagene med sykefravær, 75% de 13 neste, og 0% for de påfølgende dagene.
 *  Etter en periode på minst 16 dager uten nytt sykefravær nullstilles telleren.
 *
 *  Samme regler gjelder for sykt barn eller barnepasser
 *
 *  Se Rundskriv om tiltakspenger til § 10 – Reduksjon av ytelse på grunn av fravær
 *  - https://lovdata.no/nav/rundskriv/r76-13-02
 *  - https://confluence.adeo.no/spaces/POAO/pages/553634914/Tiltakspengeforskriften+%C2%A7+10+-+reduksjon+pga+frav%C3%A6r
 * */
private class SykedagerPeriode {
    private var sisteSykedag: LocalDate? = null
    private var antallSykedager: Int = 0

    fun oppdaterOgFinnReduksjon(nySykedag: LocalDate): ReduksjonAvYtelsePåGrunnAvFravær {
        if (erFørsteDagINyPeriode(nySykedag)) {
            antallSykedager = 1
        } else {
            antallSykedager++
        }

        sisteSykedag = nySykedag

        return when (antallSykedager) {
            in 1..ANTALL_EGENMELDINGSDAGER -> IngenReduksjon
            in (ANTALL_EGENMELDINGSDAGER + 1)..ANTALL_ARBEIDSGIVERPERIODEDAGER -> Reduksjon
            in (ANTALL_ARBEIDSGIVERPERIODEDAGER + 1)..Int.MAX_VALUE -> YtelsenFallerBort
            else -> throw IllegalStateException("Ugyldig antall sykedager: $antallSykedager")
        }
    }

    fun reset() {
        sisteSykedag = null
        antallSykedager = 0
    }

    private fun erFørsteDagINyPeriode(nySykedag: LocalDate): Boolean {
        return sisteSykedag == null || ChronoUnit.DAYS.between(
            sisteSykedag,
            nySykedag,
        ) > ANTALL_ARBEIDSGIVERPERIODEDAGER
    }

    companion object {
        private const val ANTALL_EGENMELDINGSDAGER = 3
        private const val ANTALL_ARBEIDSGIVERPERIODEDAGER = 16
    }
}

/** Kan representere enten et tidligere beregnet meldekort, eller et nytt meldekort */
private data class MeldeperiodeSomSkalBeregnes(
    val kjedeId: MeldeperiodeKjedeId,
    val meldekortId: MeldekortId,
    val dager: NonEmptyList<MeldekortDag>,
) {
    val fraOgMed: LocalDate = dager.first().dato
    val tilOgMed: LocalDate = dager.last().dato
    val periode: Periode = Periode(fraOgMed, tilOgMed)

    init {
        require(periode.antallDager == 14L)
    }
}

/** Nytt meldekort */
private fun UtfyltMeldeperiode.tilSkalBeregnes(meldekortId: MeldekortId): MeldeperiodeSomSkalBeregnes {
    return MeldeperiodeSomSkalBeregnes(
        kjedeId = this.meldeperiode.kjedeId,
        meldekortId = meldekortId,
        dager = this.dager.toNonEmptyListOrThrow(),
    )
}

/** Et tidligere beregnet meldekort som skal beregnes på nytt */
private fun Meldeperiodebehandling.tilSkalBeregnes(): MeldeperiodeSomSkalBeregnes {
    return MeldeperiodeSomSkalBeregnes(
        meldekortId = meldekortbehandlingId,
        kjedeId = kjedeId,
        dager = dager.toNonEmptyListOrThrow(),
    )
}

fun Sak.beregnRevurderingStans(
    behandlingId: RammebehandlingId,
    stansperiode: Periode,
    beregningstidspunkt: LocalDateTime,
): Beregning? {
    val behandling = hentRammebehandling(behandlingId)

    require(behandling is Revurdering && behandling.resultat is Revurderingsresultat.Stans) {
        "Behandlingen ${behandling?.id} må være en revurdering til stans"
    }

    return vedtaksliste.beregnRammebehandling(
        behandlingId = behandlingId,
        vedtaksperiode = stansperiode,
        innvilgelsesperioder = null,
        beregningstidspunkt = beregningstidspunkt,
    )
}

fun Sak.beregnOpphør(
    behandlingId: RammebehandlingId,
    opphørsperiode: Periode,
    beregningstidspunkt: LocalDateTime,
): Beregning? {
    val behandling = hentRammebehandling(behandlingId)

    require(behandling is Revurdering && behandling.resultat is Omgjøringsresultat) {
        "Behandlingen ${behandling?.id} må være en omgjøring"
    }

    return vedtaksliste.beregnRammebehandling(
        behandlingId = behandlingId,
        vedtaksperiode = opphørsperiode,
        innvilgelsesperioder = null,
        beregningstidspunkt = beregningstidspunkt,
    )
}

/**
 * Beregner en behandling der vedtaksperiode er helt eller delvis innvilget.
 *
 * @param behandlingId Søknadsbehandling eller revurdering.
 * @param vedtaksperiode Hele vedtaksperioden for behandlingen.
 * Kan være en kombinasjon av innvilgelse/avslag og/eller innvilgelse/opphør.
 * Dersom deler av vedtaksperioden ikke overlapper med [innvilgelsesperioder], gir disse periodene ikke tiltakspenger (delvis avslag)
 */
fun Sak.beregnInnvilgelse(
    behandlingId: RammebehandlingId,
    vedtaksperiode: Periode,
    innvilgelsesperioder: Innvilgelsesperioder,
    barnetilleggsperioder: Periodisering<AntallBarn>,
    beregningstidspunkt: LocalDateTime,
): Beregning? {
    return vedtaksliste.beregnRammebehandling(
        behandlingId = behandlingId,
        vedtaksperiode = vedtaksperiode,
        innvilgelsesperioder = innvilgelsesperioder,
        nyeBarnetilleggsperioder = barnetilleggsperioder,
        beregningstidspunkt = beregningstidspunkt,
    )
}

/**
 * Beregner rammebehandlingen ut fra resultatet og periodene som er lagret på den.
 * Gir `null` når resultatet ikke gir en beregning, eller når ingen meldeperioder er berørt.
 * Brukes direkte på en [Vedtaksliste] når beregningen skal gjøres mot vedtakene slik de var på et tidligere tidspunkt.
 */
fun Vedtaksliste.beregnRammebehandling(
    behandling: Rammebehandling,
    beregningstidspunkt: LocalDateTime,
): Beregning? {
    val behandlingId = behandling.id

    fun feilmelding(felt: String): String =
        "$felt kan ikke være null ved beregning." +
            " sakId: ${behandling.sakId}, saksnummer: ${behandling.saksnummer}, behandlingId: $behandlingId," +
            " status: ${behandling.status}, type: ${behandling.behandlingstype}," +
            " resultat: ${behandling.resultat::class.simpleName}"

    return when (behandling.resultat) {
        is Omgjøringsresultat.OmgjøringInnvilgelse,
        is Revurderingsresultat.Innvilgelse,
        is Revurderingsresultat.Forlengelse,
        is Søknadsbehandlingsresultat.Innvilgelse,
        -> this.beregnRammebehandling(
            behandlingId = behandlingId,
            vedtaksperiode = behandling.vedtaksperiode ?: error(feilmelding("vedtaksperiode")),
            innvilgelsesperioder = behandling.innvilgelsesperioder ?: error(feilmelding("innvilgelsesperioder")),
            nyeBarnetilleggsperioder = behandling.barnetilleggsperioder ?: error(feilmelding("barnetillegg")),
            beregningstidspunkt = beregningstidspunkt,
        )

        is Omgjøringsresultat.OmgjøringOpphør,
        is Revurderingsresultat.Stans,
        -> this.beregnRammebehandling(
            behandlingId = behandlingId,
            vedtaksperiode = behandling.vedtaksperiode ?: error(feilmelding("vedtaksperiode")),
            innvilgelsesperioder = null,
            beregningstidspunkt = beregningstidspunkt,
        )

        is Søknadsbehandlingsresultat.Avslag,
        is Omgjøringsresultat.OmgjøringIkkeValgt,
        is Søknadsbehandlingsresultat.IkkeValgt,
        is Revurderingsresultat.Ubestemt,
        -> null
    }
}

/**
 *  Beregner perioden for en rammebehandling på nytt
 *
 *  @param vedtaksperiode Hele perioden som omfattes av behandlingen (inkluderer innvilgelses og avslags/opphørs-periode).
 *  @param innvilgelsesperioder Perioder med rett til tiltakspenger innenfor [vedtaksperiode]
 * */
private fun Vedtaksliste.beregnRammebehandling(
    behandlingId: RammebehandlingId,
    vedtaksperiode: Periode,
    innvilgelsesperioder: Innvilgelsesperioder?,
    nyeBarnetilleggsperioder: Periodisering<AntallBarn>? = null,
    beregningstidspunkt: LocalDateTime,
): Beregning? {
    require(innvilgelsesperioder == null || innvilgelsesperioder.perioder.all { vedtaksperiode.inneholderHele(it) }) {
        "Vedtaksperioden $vedtaksperiode må inneholde alle innvilgelsesperiodene ${innvilgelsesperioder!!.perioder}"
    }

    val meldeperioderSomBeregnesPåNytt = meldekortvedtaksliste.meldeperiodebehandlingTidslinje
        .overlappendePeriode(vedtaksperiode)
        .verdier.map { it.tilSkalBeregnes() }
        .toNonEmptyListOrNull()

    if (meldeperioderSomBeregnesPåNytt == null) {
        return null
    }

    return BeregnMeldeperioder(
        beregningKilde = BeregningKilde.BeregningKildeRammebehandling(behandlingId),
        meldeperioderSomBeregnes = meldeperioderSomBeregnesPåNytt,
        hentAntallBarn = {
            nyeBarnetilleggsperioder?.hentVerdiForDag(it)
                ?: this.rammevedtaksliste.barnetilleggsperioder.hentVerdiForDag(it)
        },
        hentInnvilgelse = {
            if (vedtaksperiode.inneholder(it)) {
                innvilgelsesperioder?.hentVerdiForDag(it)
            } else {
                this.rammevedtaksliste.innvilgelsesperioder.hentVerdiForDag(it)
            }
        },
        gjeldendeBeregninger = this.meldeperiodeBeregninger,
        meldeperiodebehandlingerTidslinje = this.meldekortvedtaksliste.meldeperiodebehandlingTidslinje,
    ).beregn().let { Beregning(it, beregningstidspunkt) }
}

fun Sak.beregnMeldekort(
    meldekortIdSomBeregnes: MeldekortId,
    meldeperioderSomBeregnes: NonEmptyList<UtfyltMeldeperiode>,
    beregningstidspunkt: LocalDateTime,
): Beregning {
    return vedtaksliste.beregnMeldekort(
        meldekortIdSomBeregnes = meldekortIdSomBeregnes,
        meldeperioderSomBeregnes = meldeperioderSomBeregnes,
        beregningstidspunkt = beregningstidspunkt,
    )
}

/**
 * Beregner meldekortet ut fra vedtakene i lista.
 * Brukes direkte når beregningen skal gjøres mot vedtakene slik de var på et tidligere tidspunkt.
 */
fun Vedtaksliste.beregnMeldekort(
    meldekortIdSomBeregnes: MeldekortId,
    meldeperioderSomBeregnes: NonEmptyList<UtfyltMeldeperiode>,
    beregningstidspunkt: LocalDateTime,
): Beregning {
    return beregnMeldekort(
        meldekortIdSomBeregnes = meldekortIdSomBeregnes,
        meldeperioderSomBeregnes = meldeperioderSomBeregnes,
        barnetilleggsPerioder = this.rammevedtaksliste.barnetilleggsperioder,
        hentInnvilgelse = this.rammevedtaksliste.innvilgelsesperioder::hentVerdiForDag,
        gjeldendeBeregninger = this.meldeperiodeBeregninger,
        meldeperiodebehandlingerTidslinje = this.meldekortvedtaksliste.meldeperiodebehandlingTidslinje,
    ).let { Beregning(it, beregningstidspunkt) }
}

fun beregnMeldekort(
    meldekortIdSomBeregnes: MeldekortId,
    meldeperioderSomBeregnes: NonEmptyList<UtfyltMeldeperiode>,
    barnetilleggsPerioder: Periodisering<AntallBarn>,
    hentInnvilgelse: HentInnvilgelse,
    gjeldendeBeregninger: MeldeperiodeBeregningerVedtatt,
    meldeperiodebehandlingerTidslinje: Periodisering<Meldeperiodebehandling>,
): NonEmptyList<MeldeperiodeBeregning> {
    return BeregnMeldeperioder(
        meldeperioderSomBeregnes = meldeperioderSomBeregnes.map { it.tilSkalBeregnes(meldekortIdSomBeregnes) },
        hentAntallBarn = barnetilleggsPerioder::hentVerdiForDag,
        hentInnvilgelse = hentInnvilgelse,
        beregningKilde = BeregningKilde.BeregningKildeMeldekort(meldekortIdSomBeregnes),
        gjeldendeBeregninger = gjeldendeBeregninger,
        meldeperiodebehandlingerTidslinje = meldeperiodebehandlingerTidslinje,
    ).beregn()
}
