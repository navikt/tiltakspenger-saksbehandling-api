package no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater

import arrow.core.NonEmptySet
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.IkkeTomPeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForOpphør
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.InnvilgelsesperiodeKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SkalJournalføreNotat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengedeTiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ValgtBarnetillegg
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import java.time.LocalDate

sealed interface OppdaterRevurderingKommando : OppdaterBehandlingKommando {
    override val sakId: SakId
    override val behandlingId: RammebehandlingId
    override val saksbehandler: Saksbehandler
    override val correlationId: CorrelationId
    override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?
    override val begrunnelseVilkårsvurdering: Begrunnelse?

    data class Stans(
        override val sakId: SakId,
        override val behandlingId: RammebehandlingId,
        override val saksbehandler: Saksbehandler,
        override val correlationId: CorrelationId,
        override val begrunnelseVilkårsvurdering: Begrunnelse?,
        override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
        val valgteHjemler: NonEmptySet<HjemmelForStans>,
        val stansFraOgMed: ValgtStansFraOgMed,
        override val skalSendeVedtaksbrev: Boolean,
        override val prioritering: Prioritering?,
        override val skalJournalføreNotat: SkalJournalføreNotat,
    ) : OppdaterRevurderingKommando {

        /** Dersom saksbehandler har valgt at det skal stanses fra første dag som gir rett */
        val harValgtStansFraFørsteDagSomGirRett: Boolean get() = stansFraOgMed is ValgtStansFraOgMed.StansFraFørsteDagSomGirRett

        fun utledStansperiode(førsteDagSomGirRett: LocalDate, sisteDagSomGirRett: LocalDate): Periode {
            if (stansFraOgMed.stansFraOgMed != null) {
                require(stansFraOgMed.stansFraOgMed!! >= førsteDagSomGirRett) {
                    "Stans fra og med ${stansFraOgMed.stansFraOgMed} kan ikke være før første dag som gir rett $førsteDagSomGirRett"
                }
            }
            return Periode(
                fraOgMed = hentStansFraOgMed(førsteDagSomGirRett),
                tilOgMed = sisteDagSomGirRett,
            )
        }

        private fun hentStansFraOgMed(førsteDagSomGirRett: LocalDate): LocalDate {
            return stansFraOgMed.stansFraOgMed ?: førsteDagSomGirRett
        }

        sealed interface ValgtStansFraOgMed {
            val stansFraOgMed: LocalDate?

            data object StansFraFørsteDagSomGirRett : ValgtStansFraOgMed {
                override val stansFraOgMed = null
            }

            data class StansFraOgMed(override val stansFraOgMed: LocalDate) : ValgtStansFraOgMed

            companion object {
                fun create(dato: LocalDate?): ValgtStansFraOgMed {
                    return if (dato == null) {
                        StansFraFørsteDagSomGirRett
                    } else {
                        StansFraOgMed(dato)
                    }
                }
            }
        }
    }

    data class Innvilgelse(
        override val sakId: SakId,
        override val behandlingId: RammebehandlingId,
        override val saksbehandler: Saksbehandler,
        override val correlationId: CorrelationId,
        override val begrunnelseVilkårsvurdering: Begrunnelse?,
        override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
        override val innvilgelsesperioder: IkkeTomPeriodisering<InnvilgelsesperiodeKommando>,
        override val barnetillegg: Barnetillegg,
        override val skalSendeVedtaksbrev: Boolean,
        override val prioritering: Prioritering?,
        override val skalJournalføreNotat: SkalJournalføreNotat,
    ) : OppdaterRevurderingKommando,
        OppdaterBehandlingKommando.Innvilgelse

    /**
     * Saksbehandler velger bare hvilke tiltaksdeltakelser vedtaket forlenges for, en til og med-dato for hver av dem og antall dager per meldeperiode.
     * Resten utledes fra vedtaket som forlenges, se [no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.utledForlengelse].
     *
     * @param antallDagerPerMeldeperiode Kan periodiseres, men må dekke hele forlengelsen.
     * @param barnetillegg Null betyr at barnetillegget utledes på nytt fra vedtaket som forlenges.
     */
    data class Forlengelse(
        override val sakId: SakId,
        override val behandlingId: RammebehandlingId,
        override val saksbehandler: Saksbehandler,
        override val correlationId: CorrelationId,
        override val begrunnelseVilkårsvurdering: Begrunnelse?,
        override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
        val tiltaksdeltakelser: ForlengedeTiltaksdeltakelser,
        val antallDagerPerMeldeperiode: IkkeTomPeriodisering<AntallDagerForMeldeperiode>,
        val barnetillegg: ValgtBarnetillegg?,
        override val skalSendeVedtaksbrev: Boolean,
        override val prioritering: Prioritering?,
        override val skalJournalføreNotat: SkalJournalføreNotat,
    ) : OppdaterRevurderingKommando
}

sealed interface OppdaterOmgjøringKommando : OppdaterRevurderingKommando {
    val vedtaksperiode: Periode?

    data class OmgjøringInnvilgelse(
        override val sakId: SakId,
        override val behandlingId: RammebehandlingId,
        override val saksbehandler: Saksbehandler,
        override val correlationId: CorrelationId,
        override val begrunnelseVilkårsvurdering: Begrunnelse?,
        override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
        override val innvilgelsesperioder: IkkeTomPeriodisering<InnvilgelsesperiodeKommando>,
        override val barnetillegg: Barnetillegg,
        override val vedtaksperiode: Periode,
        override val skalSendeVedtaksbrev: Boolean,
        override val prioritering: Prioritering?,
        override val skalJournalføreNotat: SkalJournalføreNotat,
    ) : OppdaterOmgjøringKommando,
        OppdaterBehandlingKommando.Innvilgelse

    data class OmgjøringOpphør(
        override val sakId: SakId,
        override val behandlingId: RammebehandlingId,
        override val saksbehandler: Saksbehandler,
        override val correlationId: CorrelationId,
        override val begrunnelseVilkårsvurdering: Begrunnelse?,
        override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
        override val vedtaksperiode: Periode,
        val valgteHjemler: NonEmptySet<HjemmelForOpphør>,
        override val skalSendeVedtaksbrev: Boolean,
        override val prioritering: Prioritering?,
        override val skalJournalføreNotat: SkalJournalføreNotat,
    ) : OppdaterOmgjøringKommando

    /** Begrunnelsen og friteksten beholdes selv om resultatet ikke er valgt, slik at de ikke går tapt når saksbehandler bytter resultat. */
    data class OmgjøringIkkeValgt(
        override val sakId: SakId,
        override val behandlingId: RammebehandlingId,
        override val saksbehandler: Saksbehandler,
        override val correlationId: CorrelationId,
        override val begrunnelseVilkårsvurdering: Begrunnelse?,
        override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
        override val prioritering: Prioritering?,
    ) : OppdaterOmgjøringKommando {
        override val vedtaksperiode = null
        override val skalSendeVedtaksbrev = true
        override val skalJournalføreNotat = SkalJournalføreNotat.INGEN
    }
}
