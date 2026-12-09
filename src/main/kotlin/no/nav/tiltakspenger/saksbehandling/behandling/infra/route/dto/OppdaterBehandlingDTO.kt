package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterBehandlingKommando
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "resultat")
@JsonSubTypes(
    JsonSubTypes.Type(value = OppdaterSøknadsbehandlingDTO.Innvilgelse::class, name = "INNVILGELSE"),
    JsonSubTypes.Type(value = OppdaterSøknadsbehandlingDTO.Avslag::class, name = "AVSLAG"),
    JsonSubTypes.Type(value = OppdaterSøknadsbehandlingDTO.IkkeValgtResultat::class, name = "IKKE_VALGT"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.Innvilgelse::class, name = "REVURDERING_INNVILGELSE"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.Stans::class, name = "STANS"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.OmgjøringInnvilgelse::class, name = "OMGJØRING"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.OmgjøringOpphør::class, name = "OMGJØRING_OPPHØR"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.OmgjøringIkkeValgt::class, name = "OMGJØRING_IKKE_VALGT"),
    JsonSubTypes.Type(value = OppdaterRevurderingDTO.Forlengelse::class, name = "FORLENGELSE"),
)
sealed interface OppdaterBehandlingDTO {
    val resultat: RammebehandlingResultatTypeDTO?
    val fritekstTilVedtaksbrev: String?
    val begrunnelseVilkårsvurdering: String?
    val skalSendeVedtaksbrev: Boolean
    val prioritering: OppdaterPrioriteringDTO?
    val skalJournalføreNotat: SkalJournalføreNotatDTO

    fun tilDomene(
        sakId: SakId,
        behandlingId: RammebehandlingId,
        saksbehandler: Saksbehandler,
        correlationId: CorrelationId,
        tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
    ): OppdaterBehandlingKommando
}
