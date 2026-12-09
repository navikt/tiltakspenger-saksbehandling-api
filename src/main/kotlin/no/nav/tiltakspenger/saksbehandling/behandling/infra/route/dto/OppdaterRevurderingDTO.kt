package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto

import arrow.core.toNonEmptySetOrThrow
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.periode.PeriodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterOmgjøringKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterRevurderingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterRevurderingKommando.Stans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterRevurderingKommando.Stans.ValgtStansFraOgMed
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.barnetillegg.OppdaterBarnetilleggDTO
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse.Companion.toBegrunnelse
import java.time.LocalDate

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "resultat")
@JsonSubTypes(
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.Innvilgelse::class, name = "REVURDERING_INNVILGELSE"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.Stans::class, name = "STANS"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.OmgjøringInnvilgelse::class, name = "OMGJØRING"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.Forlengelse::class, name = "FORLENGELSE"),
)
sealed interface OppdaterRevurderingDTO : OppdaterBehandlingDTO {

    data class Innvilgelse(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
        val barnetillegg: OppdaterBarnetilleggDTO,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterRevurderingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.REVURDERING_INNVILGELSE

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterRevurderingKommando.Innvilgelse {
            val innvilgelsesperioder = innvilgelsesperioder.tilKommando()

            return OppdaterRevurderingKommando.Innvilgelse(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.let { FritekstTilVedtaksbrev.create(it) },
                innvilgelsesperioder = innvilgelsesperioder,
                barnetillegg = barnetillegg.tilBarnetillegg(innvilgelsesperioder.perioder, tillaterIdent),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    /**
     * @param innvilgelsesperioder Periodene for tiltaksdeltakelsene vedtaket forlenges for, som ved en innvilgelse.
     * Må starte på den første dagen som forlenges, og kan ha hull.
     * @param barnetillegg Null betyr at barnetillegget utledes fra vedtaket som forlenges.
     */
    data class Forlengelse(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
        val barnetillegg: OppdaterBarnetilleggDTO?,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterRevurderingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.FORLENGELSE

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterRevurderingKommando.Forlengelse {
            return OppdaterRevurderingKommando.Forlengelse(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.let { FritekstTilVedtaksbrev.create(it) },
                innvilgelsesperioder = innvilgelsesperioder.tilKommando(),
                barnetillegg = barnetillegg?.tilValgtBarnetillegg(tillaterIdent),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    data class Stans(
        override val begrunnelseVilkårsvurdering: String? = null,
        override val fritekstTilVedtaksbrev: String? = null,
        val valgteHjemler: List<HjemmelForStansDTO>,
        val harValgtStansFraFørsteDagSomGirRett: Boolean,
        val stansFraOgMed: LocalDate?,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterRevurderingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.STANS

        init {
            if (harValgtStansFraFørsteDagSomGirRett) {
                require(stansFraOgMed == null) { "stansFraOgMed må være null når harValgtStansFraFørsteDagSomGirRett er true" }
            } else {
                requireNotNull(stansFraOgMed) { "stansFraOgMed kan ikke være null når harValgtStansFraFørsteDagSomGirRett er false" }
            }
        }

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterRevurderingKommando.Stans {
            return Stans(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.let { FritekstTilVedtaksbrev.create(it) },
                stansFraOgMed = ValgtStansFraOgMed.create(stansFraOgMed),
                valgteHjemler = valgteHjemler.toDomain().toNonEmptySetOrThrow(),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    data class OmgjøringInnvilgelse(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
        val barnetillegg: OppdaterBarnetilleggDTO,
        val vedtaksperiode: PeriodeDTO,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterRevurderingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.OMGJØRING

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterOmgjøringKommando.OmgjøringInnvilgelse {
            val innvilgelsesperioder = innvilgelsesperioder.tilKommando()

            return OppdaterOmgjøringKommando.OmgjøringInnvilgelse(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.let { FritekstTilVedtaksbrev.create(it) },
                innvilgelsesperioder = innvilgelsesperioder,
                barnetillegg = barnetillegg.tilBarnetillegg(innvilgelsesperioder.perioder, tillaterIdent),
                vedtaksperiode = vedtaksperiode.toDomain(),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    data class OmgjøringOpphør(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        val vedtaksperiode: PeriodeDTO,
        val valgteHjemler: List<HjemmelForOpphørDTO>,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterRevurderingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.OMGJØRING_OPPHØR

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterOmgjøringKommando.OmgjøringOpphør {
            return OppdaterOmgjøringKommando.OmgjøringOpphør(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.let { FritekstTilVedtaksbrev.create(it) },
                vedtaksperiode = vedtaksperiode.toDomain(),
                valgteHjemler = valgteHjemler.toDomain(),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    data class OmgjøringIkkeValgt(
        override val fritekstTilVedtaksbrev: String? = null,
        override val begrunnelseVilkårsvurdering: String? = null,
        override val prioritering: OppdaterPrioriteringDTO? = null,
    ) : OppdaterRevurderingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.OMGJØRING_IKKE_VALGT
        override val skalSendeVedtaksbrev = true
        override val skalJournalføreNotat = SkalJournalføreNotatDTO.INGEN

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterOmgjøringKommando.OmgjøringIkkeValgt {
            return OppdaterOmgjøringKommando.OmgjøringIkkeValgt(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.let { FritekstTilVedtaksbrev.create(it) },
                prioritering = prioritering?.tilDomene(),
            )
        }
    }
}
