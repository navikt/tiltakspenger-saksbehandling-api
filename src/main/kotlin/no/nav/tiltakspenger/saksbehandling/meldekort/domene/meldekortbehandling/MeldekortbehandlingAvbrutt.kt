package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.beregning.Utbetalingskontroll
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import no.nav.tiltakspenger.saksbehandling.felles.Avbrutt
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.felles.MeldekortbehandlingBeslutterEndringer
import no.nav.tiltakspenger.saksbehandling.felles.Ventestatus
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagebehandling
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.Navkontor
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simulering
import java.time.Clock
import java.time.LocalDateTime

/**
 * En meldekortbehandling som er avbrutt av saksbehandler, eller automatisk som følge av at meldeperiodene som behandles ikke lengre gir rett til tiltakspenger.
 *
 * En avbrutt meldekortbehandling fører til at meldekort fra bruker på det tidspunktet ansees som "behandlet".
 * (TODO: bedre/mer eksplisitt måte å behandle meldekort fra bruker)
 */
data class MeldekortbehandlingAvbrutt(
    override val id: MeldekortId,
    override val sakId: SakId,
    override val saksnummer: Saksnummer,
    override val fnr: Fnr,
    override val opprettet: LocalDateTime,
    override val simulering: Simulering?,
    override val saksbehandler: String?,
    override val navkontor: Navkontor,
    override val begrunnelse: Begrunnelse?,
    override val attesteringer: Attesteringer,
    override val avbrutt: Avbrutt?,
    override val sistEndret: LocalDateTime,
    override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
    override val meldeperioder: Meldeperiodebehandlinger,
    override val skalJournalføreVedtaksbrev: Boolean,
    override val skalDistribuereVedtaksbrev: Boolean,
    override val skalJournalføreNotat: Boolean,
    override val beslutterEndringer: MeldekortbehandlingBeslutterEndringer,
    override val prioritering: Prioritering?,
    override val ventestatus: Ventestatus,
    override val klagebehandling: Klagebehandling?,
    override val erAkkumulator: Boolean,
) : Meldekortbehandling {
    override val iverksattTidspunkt = null
    override val sendtTilBeslutning = null

    override val status = MeldekortbehandlingStatus.AVBRUTT

    override val beslutter = null

    /** En avbrutt behandling skal aldri videre i flyten, så kontrollen er uten verdi og beholdes ikke. */
    override val utbetalingskontroll: Utbetalingskontroll? = null

    init {
        initKlagebehandling()
    }

    override val beløpTotal = beregning?.totalBeløp
    override val ordinærBeløp = beregning?.ordinærBeløp
    override val barnetilleggBeløp = beregning?.barnetilleggBeløp

    override fun oppdaterSimulering(simulering: Simulering?): Meldekortbehandling {
        throw IllegalStateException("Kan ikke oppdatere simulering på avbrutt meldekortbehandling")
    }

    override fun oppdaterUtbetalingskontroll(oppdatertKontroll: Utbetalingskontroll?, clock: Clock): Meldekortbehandling {
        throw IllegalStateException("Kan ikke oppdatere utbetalingskontroll på avbrutt meldekortbehandling")
    }

    override fun oppdaterKlagebehandling(klagebehandling: Klagebehandling): Meldekortbehandling {
        require(this.klagebehandling?.id == klagebehandling.id) {
            "Kan ikke oppdatere meldekortbehandling $id med en annen klagebehandling enn den er knyttet til"
        }
        return this.copy(klagebehandling = klagebehandling)
    }
}
