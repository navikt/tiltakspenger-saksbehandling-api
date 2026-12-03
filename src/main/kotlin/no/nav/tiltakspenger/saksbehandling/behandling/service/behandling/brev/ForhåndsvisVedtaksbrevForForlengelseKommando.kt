package no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev

import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.periodisering.IkkeTomPeriodisering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengedeTiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ValgtBarnetillegg

/**
 * Forhåndsviser vedtaksbrevet for en forlengelse med verdiene saksbehandler har i skjemaet.
 * Perioden og barnetillegget utledes som ved oppdatering av forlengelsen.
 *
 * @param barnetillegg Null betyr at barnetillegget utledes fra vedtaket som forlenges.
 */
data class ForhåndsvisVedtaksbrevForForlengelseKommando(
    override val sakId: SakId,
    override val behandlingId: RammebehandlingId,
    override val correlationId: CorrelationId,
    override val saksbehandler: Saksbehandler,
    override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
    val tiltaksdeltakelser: ForlengedeTiltaksdeltakelser,
    val antallDagerPerMeldeperiode: IkkeTomPeriodisering<AntallDagerForMeldeperiode>,
    val barnetillegg: ValgtBarnetillegg?,
) : ForhåndsvisVedtaksbrevForRevurderingKommando
