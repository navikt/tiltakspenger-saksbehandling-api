@file:Suppress("UnusedImport")

package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo

import arrow.atomic.Atomic
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlinger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import java.time.LocalDateTime

class RammebehandlingFakeRepo : RammebehandlingRepo {
    private val data = Atomic(mutableMapOf<RammebehandlingId, Rammebehandling>())

    val alle get() = data.get().values.toList()

    override fun lagre(
        behandling: Rammebehandling,
        transactionContext: TransactionContext?,
    ) {
        data.get()[behandling.id] = behandling
    }

    override fun oppdaterSimuleringMetadata(
        behandlingId: RammebehandlingId,
        originalResponseBody: String?,
        sessionContext: SessionContext,
    ) {
        // No-op
    }

    override fun hent(
        behandlingId: RammebehandlingId,
        sessionContext: SessionContext?,
    ): Rammebehandling {
        return data.get()[behandlingId]!!
    }

    override fun hentBehandlingerTilDatadeling(limit: Int): List<Rammebehandling> {
        return data.get().values.filter {
            it.sendtTilDatadeling == null
        }
    }

    override fun markerSendtTilDatadeling(id: RammebehandlingId, tidspunkt: LocalDateTime) {
        val behandling = data.get()[id]!!

        data.get()[id] = when (behandling) {
            is Revurdering -> behandling.copy(sendtTilDatadeling = tidspunkt)
            is Søknadsbehandling -> behandling.copy(sendtTilDatadeling = tidspunkt)
        }
    }

    override fun hentAutomatiskeSoknadsbehandlingIder(limit: Int): List<RammebehandlingId> {
        return data.get().values.filter {
            it.erUnderAutomatiskBehandling
        }.filterIsInstance<Søknadsbehandling>().map { it.id }
    }

    override fun hentAutomatiskeRevurderingIder(limit: Int): List<RammebehandlingId> {
        return data.get().values.filter {
            it.erUnderAutomatiskBehandling
        }.filterIsInstance<Revurdering>().sortedBy { it.opprettet }.take(limit).map { it.id }
    }

    override fun taBehandlingSaksbehandler(
        rammebehandling: Rammebehandling,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id

        val behandling = data.get()[behandlingId]
        requireNotNull(behandling) {
            "Behandling med id $behandlingId finnes ikke"
        }
        require(behandling.saksbehandler == null) {
            "Saksbehandler ${behandling.saksbehandler} er ikke null"
        }
        data.get()[behandlingId] = rammebehandling
        return true
    }

    override fun taBehandlingBeslutter(
        rammebehandling: Rammebehandling,
        sessionContext: SessionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id
        val behandling = data.get()[behandlingId]
        requireNotNull(behandling) {
            "Behandling med id $behandlingId finnes ikke"
        }
        require(behandling.beslutter == null) {
            "Behandling ${behandling.saksbehandler} er ikke null"
        }

        data.get()[behandlingId] = rammebehandling

        return true
    }

    override fun angreBehandling(
        rammebehandling: Rammebehandling,
        forventetSendtTilBeslutning: LocalDateTime?,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id
        val behandling = data.get()[behandlingId]
        if (behandling == null ||
            rammebehandling.saksbehandler != behandling.saksbehandler ||
            behandling.sendtTilBeslutning != forventetSendtTilBeslutning ||
            behandling.ventestatus.erSattPåVent ||
            (
                behandling.status != Rammebehandlingsstatus.KLAR_TIL_BESLUTNING &&
                    behandling.status != Rammebehandlingsstatus.UNDER_BESLUTNING
                )
        ) {
            return false
        }
        data.get()[behandlingId] = rammebehandling
        return true
    }

    override fun lagreHvisFortsattUnderBeslutning(
        rammebehandling: Rammebehandling,
        utøvendeBeslutter: Saksbehandler,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id
        val behandling = data.get()[behandlingId]

        if (behandling == null ||
            behandlingId != behandling.id ||
            utøvendeBeslutter.navIdent != behandling.beslutter ||
            rammebehandling.sendtTilBeslutning != behandling.sendtTilBeslutning ||
            behandling.status != Rammebehandlingsstatus.UNDER_BESLUTNING
        ) {
            return false
        }

        data.get()[behandlingId] = rammebehandling
        return true
    }

    override fun lagreAutomatiskOpprettedeGrunner(
        revurdering: Revurdering,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandling = data.get()[revurdering.id]
        if (behandling !is Revurdering ||
            behandling.resultat !is Revurderingsresultat.Ubestemt ||
            (behandling.status != Rammebehandlingsstatus.KLAR_TIL_BEHANDLING && behandling.status != Rammebehandlingsstatus.UNDER_BEHANDLING) ||
            (behandling.saksbehandler == null) != (revurdering.saksbehandler == null)
        ) {
            return false
        }
        data.get()[revurdering.id] = when (revurdering.saksbehandler) {
            null -> behandling.copy(
                automatiskOpprettedeGrunner = revurdering.automatiskOpprettedeGrunner,
                saksopplysninger = revurdering.saksopplysninger,
            )

            else -> behandling.copy(automatiskOpprettedeGrunner = revurdering.automatiskOpprettedeGrunner)
        }
        return true
    }

    override fun tildelOgKonverterUbestemtRevurdering(
        revurdering: Revurdering,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandling = data.get()[revurdering.id]
        if (behandling !is Revurdering ||
            behandling.resultat !is Revurderingsresultat.Ubestemt ||
            behandling.status != Rammebehandlingsstatus.KLAR_TIL_BEHANDLING ||
            behandling.saksbehandler != null ||
            behandling.ventestatus.erSattPåVent ||
            behandling.automatiskOpprettedeGrunner != revurdering.automatiskOpprettedeGrunner
        ) {
            return false
        }
        data.get()[revurdering.id] = revurdering
        return true
    }

    override fun hentTilbake(
        rammebehandling: Rammebehandling,
        forventetSendtTilBeslutning: LocalDateTime?,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id
        val behandling = data.get()[behandlingId]

        if (behandling == null ||
            behandling.status != Rammebehandlingsstatus.KLAR_TIL_BESLUTNING ||
            behandling.saksbehandler != AUTOMATISK_SAKSBEHANDLER_ID ||
            behandling.sendtTilBeslutning != forventetSendtTilBeslutning ||
            behandling.ventestatus.erSattPåVent
        ) {
            return false
        }
        data.get()[behandlingId] = rammebehandling
        return true
    }

    override fun overtaSaksbehandler(
        rammebehandling: Rammebehandling,
        nåværendeSaksbehandler: String,
        transactionContext: TransactionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id
        val behandling = data.get()[behandlingId]
        require(behandling != null && behandling.saksbehandler == nåværendeSaksbehandler) {
            "Behandling med id $behandlingId finnes ikke eller har ikke saksbehandler $nåværendeSaksbehandler"
        }
        data.get()[behandlingId] = rammebehandling
        return true
    }

    override fun overtaBeslutter(
        rammebehandling: Rammebehandling,
        nåværendeBeslutter: String,
        sessionContext: SessionContext?,
    ): Boolean {
        val behandlingId = rammebehandling.id
        val behandling = data.get()[behandlingId]
        require(behandling != null && behandling.beslutter == nåværendeBeslutter) {
            "Behandling med id $behandlingId finnes ikke eller har ikke beslutter $nåværendeBeslutter"
        }
        data.get()[behandlingId] = rammebehandling
        return true
    }

    fun hentRammebehandlingerForSakId(sakId: SakId): Rammebehandlinger {
        return Rammebehandlinger(
            data.get().values.filter { it.sakId == sakId },
        )
    }
}
