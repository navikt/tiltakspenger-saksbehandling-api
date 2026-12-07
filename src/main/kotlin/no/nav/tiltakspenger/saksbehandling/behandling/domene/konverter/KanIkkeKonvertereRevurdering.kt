package no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter

import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.felles.Loggbar
import no.nav.tiltakspenger.saksbehandling.felles.Loggkontekst

sealed interface KanIkkeKonvertereRevurdering : Loggbar {

    data object ErIkkeRevurdering : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Bare revurderinger kan konverteres")
    }

    data object MåVæreSaksbehandler : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Utøvende saksbehandler mangler saksbehandlerrollen")
    }

    data class MåVæreUnderBehandling(val status: Rammebehandlingsstatus) : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen må være under behandling, eller ubestemt og klar til behandling. Status er $status")
    }

    data class EiesAvAnnenSaksbehandler(val eiesAvSaksbehandler: String?) : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen er tildelt $eiesAvSaksbehandler, og kan bare konverteres av den tildelte saksbehandleren")
    }

    /** Å ta en behandling som er på vent setter den under behandling uten å gjenoppta den, så status alene er ikke nok. */
    data object ErSattPåVent : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen er satt på vent")
    }

    /** Klagebehandlingen er knyttet til revurderingen slik den ble startet, så den kan ikke bytte type. */
    data object HarKlagebehandling : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen er knyttet til en klagebehandling")
    }

    /** Saksbehandler valgte konverteringen uten å ha sett alle endringene i tiltaksdeltakelsen. */
    data class HarNyeAutomatiskOpprettedeGrunner(val antallViste: Int, val antall: Int) : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen har $antall automatisk opprettede grunner, men saksbehandler fikk vist $antallViste")
    }

    data object HarAlleredeTypen : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen er allerede av typen den skal konverteres til")
    }

    /** Tilsvarer at [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv] er null. */
    data class VedtaketKanIkkeForlenges(val vedtakId: VedtakId) : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Vedtaket $vedtakId finnes ikke på saken eller kan ikke forlenges")
    }

    /** En ubestemt revurdering som skulle tildeles, er tatt, satt på vent, avbrutt eller har fått nye grunner siden den ble lastet. */
    data object BehandlingenErEndret : KanIkkeKonvertereRevurdering {
        override val loggkontekst = Loggkontekst(melding = "Revurderingen er endret siden den ble lastet, og kunne ikke tildeles og konverteres")
    }
}
