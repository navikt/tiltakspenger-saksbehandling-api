package no.nav.tiltakspenger.saksbehandling.behandling.domene.tilBeslutter

import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler

data class SendBehandlingTilBeslutningKommando(
    val sakId: SakId,
    val behandlingId: RammebehandlingId,
    val saksbehandler: Saksbehandler,
    val correlationId: CorrelationId,
    val meldingTilBeslutter: NonBlankString?,
)
