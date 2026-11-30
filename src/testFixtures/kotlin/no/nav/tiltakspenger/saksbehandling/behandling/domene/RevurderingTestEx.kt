package no.nav.tiltakspenger.saksbehandling.behandling.domene

import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import no.nav.tiltakspenger.saksbehandling.felles.RammebehandlingBeslutterEndringer
import no.nav.tiltakspenger.saksbehandling.felles.Ventestatus
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagebehandling
import java.time.LocalDateTime

/**
 * Revurdering til innvilgelse er faset ut, og prod kan ikke lenger opprette nye.
 * Revurderinger som allerede er åpne skal fortsatt kunne behandles, så testene trenger en måte å lage dem på.
 * Bygger revurderingen slik prod gjorde før utfasingen.
 */
fun Revurdering.Companion.opprettInnvilgelse(
    sakId: SakId,
    saksnummer: Saksnummer,
    fnr: Fnr,
    saksbehandler: Saksbehandler?,
    saksopplysninger: Saksopplysninger,
    opprettet: LocalDateTime,
    klagebehandling: Klagebehandling?,
    revurderingId: RammebehandlingId = RammebehandlingId.random(),
): Revurdering = Revurdering(
    id = revurderingId,
    sakId = sakId,
    saksnummer = saksnummer,
    fnr = fnr,
    status = if (saksbehandler != null) Rammebehandlingsstatus.UNDER_BEHANDLING else Rammebehandlingsstatus.KLAR_TIL_BEHANDLING,
    saksbehandler = saksbehandler?.navIdent,
    saksopplysninger = saksopplysninger,
    opprettet = opprettet,
    sistEndret = opprettet,
    resultat = Revurderingsresultat.Innvilgelse.empty,
    attesteringer = Attesteringer.empty(),
    sendtTilBeslutning = null,
    beslutter = null,
    fritekstTilVedtaksbrev = null,
    iverksattTidspunkt = null,
    sendtTilDatadeling = null,
    avbrutt = null,
    ventestatus = Ventestatus(),
    venterTil = null,
    begrunnelseVilkårsvurdering = null,
    utbetaling = null,
    utbetalingskontroll = null,
    klagebehandling = klagebehandling,
    skalSendeVedtaksbrev = true,
    prioritering = null,
    skalJournalføreNotat = SkalJournalføreNotat.INGEN,
    beslutterEndringer = RammebehandlingBeslutterEndringer(
        skalJournalføreNotat = null,
    ),
    automatiskOpprettedeGrunner = null,
)
