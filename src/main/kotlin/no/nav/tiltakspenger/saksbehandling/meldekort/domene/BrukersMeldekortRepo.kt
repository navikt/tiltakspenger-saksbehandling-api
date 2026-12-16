package no.nav.tiltakspenger.saksbehandling.meldekort.domene

import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import java.time.LocalDateTime

interface BrukersMeldekortRepo {
    /** Et nytt meldekort er aldri prioritert, så [BrukersMeldekort.prioritering] lagres ikke. */
    fun lagre(
        brukersMeldekort: BrukersMeldekort,
        sessionContext: SessionContext? = null,
    )

    fun hentForMeldekortId(
        meldekortId: MeldekortId,
        sessionContext: SessionContext? = null,
    ): BrukersMeldekort?

    /**
     * Gir ett meldekort per sak: det nyeste meldekortet i den eldste kjeden som har meldekort som venter på automatisk behandling.
     * Bare det nyeste ubehandlede meldekortet i en kjede er grunnlag for behandlingen, se [no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.harNyereUbehandletMeldekort].
     * Står dette meldekortet og venter på neste forsøk, hentes ingenting fra saken.
     * Sakene sorteres etter når det valgte meldekortet ble mottatt, eldst først, slik at nye meldekort ikke stadig sniker foran meldekort som har ventet lenger.
     * @param nå meldekort med neste forsøk etter dette tidspunktet hentes ikke.
     */
    fun hentMeldekortSomSkalBehandlesAutomatisk(
        nå: LocalDateTime,
        limit: Int,
        sessionContext: SessionContext? = null,
    ): List<BrukersMeldekort>

    /** @param prioritering Erstatter prioriteringen meldekortet har fra før. */
    fun oppdaterAutomatiskBehandletStatus(
        meldekortId: MeldekortId,
        status: MeldekortBehandletAutomatiskStatus,
        behandlesAutomatisk: Boolean,
        metadata: Forsøkshistorikk,
        prioritering: Prioritering?,
        sessionContext: SessionContext? = null,
    )

    fun markerSomAutomatiskBehandlet(
        meldekortId: MeldekortId,
        metadata: Forsøkshistorikk,
        sessionContext: SessionContext?,
    )

    /**
     * Lagrer [BrukersMeldekort.behandlingId] for meldekortene fra bruker som den iverksatte eller avbrutte [meldekortbehandling] behandlet.
     * Må kalles i samme transaksjon som iverksettelsen eller avbrytelsen.
     * Kaster dersom et av meldekortene allerede er behandlet, slik at transaksjonen rulles tilbake i stedet for å overskrive markeringen.
     */
    fun markerSomBehandlet(
        meldekortbehandling: Meldekortbehandling,
        sessionContext: SessionContext?,
    )
}
