package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt

import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.saksbehandling.felles.ServiceCommand

data class AvbrytMeldekortbehandlingKommando(
    val sakId: SakId,
    val meldekortId: MeldekortId,
    val begrunnelse: NonBlankString,
    /**
     * Om meldekortene fra bruker som behandlingen er knyttet til, skal markeres som behandlet av den.
     * Er den `false`, kobles meldekortene fra behandlingen, slik at de igjen venter på behandling.
     */
    val markerMeldekortSomBehandlet: Boolean,
    override val saksbehandler: Saksbehandler,
    override val correlationId: CorrelationId,
) : ServiceCommand
