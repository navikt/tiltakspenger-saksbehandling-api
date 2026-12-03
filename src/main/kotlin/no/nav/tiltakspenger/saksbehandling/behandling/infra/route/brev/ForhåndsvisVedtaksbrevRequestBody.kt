package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.brev

import arrow.core.toNonEmptySetOrThrow
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.periode.PeriodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev.Companion.toFritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.barnetillegg.OppdaterBarnetilleggDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.AntallDagerPerMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.ForlengetTiltaksdeltakelseDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.HjemmelForOpphørDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.HjemmelForStansDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.InnvilgelsesperioderDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.ValgtHjemmelForAvslagDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilForlengedeTiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilKommando
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.tilPeriodisering
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.toAvslagsgrunnlag
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.toDomain
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForForlengelseKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForOmgjøringInnvilgelseKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForOmgjøringOpphørKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForRevurderingInnvilgelseKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForRevurderingStansKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForSøknadsbehandlingAvslagKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevForSøknadsbehandlingInnvilgelseKommando
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisVedtaksbrevKommando
import java.time.LocalDate

/**
 * Skal kun brukes av route-laget.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "resultat")
@JsonSubTypes(
    JsonSubTypes.Type(
        value = ForhåndsvisVedtaksbrevRequestBody.SøknadsbehandlingInnvilgelse::class,
        name = "INNVILGELSE",
    ),
    JsonSubTypes.Type(value = ForhåndsvisVedtaksbrevRequestBody.SøknadsbehandlingAvslag::class, name = "AVSLAG"),
    JsonSubTypes.Type(
        value = ForhåndsvisVedtaksbrevRequestBody.RevurderingInnvilgelse::class,
        name = "REVURDERING_INNVILGELSE",
    ),
    JsonSubTypes.Type(value = ForhåndsvisVedtaksbrevRequestBody.RevurderingStans::class, name = "STANS"),
    JsonSubTypes.Type(value = ForhåndsvisVedtaksbrevRequestBody.OmgjøringInnvilgelse::class, name = "OMGJØRING"),
    JsonSubTypes.Type(value = ForhåndsvisVedtaksbrevRequestBody.OmgjøringOpphør::class, name = "OMGJØRING_OPPHØR"),
    JsonSubTypes.Type(value = ForhåndsvisVedtaksbrevRequestBody.Forlengelse::class, name = "FORLENGELSE"),
)
sealed interface ForhåndsvisVedtaksbrevRequestBody {
    fun toDomain(
        sakId: SakId,
        behandlingId: RammebehandlingId,
        correlationId: CorrelationId,
        saksbehandler: Saksbehandler,
    ): ForhåndsvisVedtaksbrevKommando

    data class SøknadsbehandlingInnvilgelse(
        val fritekst: String?,
        val barnetillegg: OppdaterBarnetilleggDTO?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForSøknadsbehandlingInnvilgelseKommando {
            return ForhåndsvisVedtaksbrevForSøknadsbehandlingInnvilgelseKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                innvilgelsesperioder = innvilgelsesperioder.tilKommando(),
                barnetillegg = barnetillegg?.tilValgtBarnetillegg(),
            )
        }
    }

    data class SøknadsbehandlingAvslag(
        val fritekst: String?,
        val avslagsgrunner: List<ValgtHjemmelForAvslagDTO>,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForSøknadsbehandlingAvslagKommando {
            return ForhåndsvisVedtaksbrevForSøknadsbehandlingAvslagKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                avslagsgrunner = avslagsgrunner.toAvslagsgrunnlag(),
            )
        }
    }

    data class RevurderingInnvilgelse(
        val fritekst: String?,
        val barnetillegg: OppdaterBarnetilleggDTO?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForRevurderingInnvilgelseKommando {
            return ForhåndsvisVedtaksbrevForRevurderingInnvilgelseKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                innvilgelsesperioder = innvilgelsesperioder.tilKommando(),
                barnetillegg = barnetillegg?.tilValgtBarnetillegg(),
            )
        }
    }

    data class RevurderingStans(
        val fritekst: String?,
        val harValgtStansFraFørsteDagSomGirRett: Boolean?,
        val stansFraOgMed: LocalDate?,
        val valgteHjemler: List<HjemmelForStansDTO>,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForRevurderingStansKommando {
            return ForhåndsvisVedtaksbrevForRevurderingStansKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                valgteHjemler = valgteHjemler.toDomain().toNonEmptySetOrThrow(),
                stansFraOgMed = stansFraOgMed,
            )
        }
    }

    data class OmgjøringInnvilgelse(
        val fritekst: String?,
        val innvilgelsesperioder: InnvilgelsesperioderDTO,
        val barnetillegg: OppdaterBarnetilleggDTO?,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForOmgjøringInnvilgelseKommando {
            return ForhåndsvisVedtaksbrevForOmgjøringInnvilgelseKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                innvilgelsesperioder = innvilgelsesperioder.tilKommando(),
                barnetillegg = barnetillegg?.tilValgtBarnetillegg(),
            )
        }
    }

    data class OmgjøringOpphør(
        val fritekst: String?,
        val vedtaksperiode: PeriodeDTO,
        val valgteHjemler: List<HjemmelForOpphørDTO>,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForOmgjøringOpphørKommando {
            return ForhåndsvisVedtaksbrevForOmgjøringOpphørKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                vedtaksperiode = vedtaksperiode.toDomain(),
                valgteHjemler = valgteHjemler.toDomain(),
            )
        }
    }

    /**
     * @param antallDagerPerMeldeperiode Kan periodiseres, men periodene må dekke hele forlengelsen uten hull eller overlapp.
     * @param barnetillegg Null betyr at barnetillegget utledes fra vedtaket som forlenges.
     */
    data class Forlengelse(
        val fritekst: String?,
        val tiltaksdeltakelser: List<ForlengetTiltaksdeltakelseDTO>,
        val antallDagerPerMeldeperiode: List<AntallDagerPerMeldeperiodeDTO>,
        val barnetillegg: OppdaterBarnetilleggDTO?,
    ) : ForhåndsvisVedtaksbrevRequestBody {
        override fun toDomain(
            sakId: SakId,
            behandlingId: RammebehandlingId,
            correlationId: CorrelationId,
            saksbehandler: Saksbehandler,
        ): ForhåndsvisVedtaksbrevForForlengelseKommando {
            return ForhåndsvisVedtaksbrevForForlengelseKommando(
                sakId = sakId,
                behandlingId = behandlingId,
                correlationId = correlationId,
                saksbehandler = saksbehandler,
                fritekstTilVedtaksbrev = fritekst?.toFritekstTilVedtaksbrev(),
                tiltaksdeltakelser = tiltaksdeltakelser.tilForlengedeTiltaksdeltakelser(),
                antallDagerPerMeldeperiode = antallDagerPerMeldeperiode.tilPeriodisering(),
                barnetillegg = barnetillegg?.tilValgtBarnetillegg(),
            )
        }
    }
}
