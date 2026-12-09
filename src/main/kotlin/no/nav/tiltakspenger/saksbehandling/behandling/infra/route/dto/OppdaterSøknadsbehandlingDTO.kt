package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev.Companion.toFritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterSøknadsbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.barnetillegg.OppdaterBarnetilleggDTO
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse.Companion.toBegrunnelse

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "resultat")
@JsonSubTypes(
    JsonSubTypes.Type(value = OppdaterSøknadsbehandlingDTO.Innvilgelse::class, name = "INNVILGELSE"),
    JsonSubTypes.Type(value = OppdaterSøknadsbehandlingDTO.Avslag::class, name = "AVSLAG"),
    JsonSubTypes.Type(value = OppdaterSøknadsbehandlingDTO.IkkeValgtResultat::class, name = "IKKE_VALGT"),
)
sealed interface OppdaterSøknadsbehandlingDTO : OppdaterBehandlingDTO {
    override fun tilDomene(
        sakId: SakId,
        behandlingId: RammebehandlingId,
        saksbehandler: Saksbehandler,
        correlationId: CorrelationId,
        tillaterIdent: (Fnr) -> Boolean,
    ): OppdaterSøknadsbehandlingKommando

    data class Innvilgelse(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
        val barnetillegg: OppdaterBarnetilleggDTO,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterSøknadsbehandlingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.INNVILGELSE

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterSøknadsbehandlingKommando.Innvilgelse {
            val innvilgelsesperioder = innvilgelsesperioder.tilKommando()

            return OppdaterSøknadsbehandlingKommando.Innvilgelse(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.toFritekstTilVedtaksbrev(),
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                innvilgelsesperioder = innvilgelsesperioder,
                barnetillegg = barnetillegg.tilBarnetillegg(innvilgelsesperioder.perioder, tillaterIdent),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    data class Avslag(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        val avslagsgrunner: List<ValgtHjemmelForAvslagDTO>,
        override val skalSendeVedtaksbrev: Boolean = true,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterSøknadsbehandlingDTO {
        override val resultat: RammebehandlingResultatTypeDTO = RammebehandlingResultatTypeDTO.AVSLAG

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterSøknadsbehandlingKommando {
            return OppdaterSøknadsbehandlingKommando.Avslag(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.toFritekstTilVedtaksbrev(),
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                avslagsgrunner = avslagsgrunner.toAvslagsgrunnlag(),
                skalSendeVedtaksbrev = skalSendeVedtaksbrev,
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }

    data class IkkeValgtResultat(
        override val fritekstTilVedtaksbrev: String?,
        override val begrunnelseVilkårsvurdering: String?,
        override val prioritering: OppdaterPrioriteringDTO? = null,
        override val skalJournalføreNotat: SkalJournalføreNotatDTO = SkalJournalføreNotatDTO.INGEN,
    ) : OppdaterSøknadsbehandlingDTO {
        override val resultat = null
        override val skalSendeVedtaksbrev: Boolean = true

        override fun tilDomene(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            saksbehandler: Saksbehandler,
            correlationId: CorrelationId,
            tillaterIdent: (Fnr) -> Boolean,
        ): OppdaterSøknadsbehandlingKommando {
            return OppdaterSøknadsbehandlingKommando.IkkeValgtResultat(
                sakId = sakId,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                correlationId = correlationId,
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.toFritekstTilVedtaksbrev(),
                begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.toBegrunnelse(),
                prioritering = prioritering?.tilDomene(),
                skalJournalføreNotat = skalJournalføreNotat.toDomain(),
            )
        }
    }
}
