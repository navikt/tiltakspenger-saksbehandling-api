package no.nav.tiltakspenger.saksbehandling.benk.domene

/**
 * De fanespesifikke kategoriene benken filtrerer og viser på.
 * Alle er benkens egne typer, slik at benken kan endre visningen uten å endre domenet den leser fra.
 */

enum class BenkSøknadstype {
    DIGITAL,
    PAPIR_SKJEMA,
    PAPIR_FRIHAND,
    MODIA,
    ANNET,
}

enum class BenkSøknadsbehandlingResultat {
    INNVILGELSE,
    AVSLAG,
    IKKE_VALGT,
}

enum class BenkRevurderingResultat {
    STANS,
    REVURDERING_INNVILGELSE,
    OMGJØRING,
    OMGJØRING_OPPHØR,
    OMGJØRING_IKKE_VALGT,
    FORLENGELSE,
    UBESTEMT,
}

enum class BenkKlagebehandlingResultat {
    AVVIST,
    OMGJØR,
    OPPRETTHOLDT,
}

/**
 * Klagebehandling har ingen beslutter og ingen automatisk flyt, så statusene er færre enn for de andre fanene.
 * En klage mottatt fra klageinstansen vises som [KLAR_TIL_FERDIGSTILLING], fordi det eneste som gjenstår er å ferdigstille.
 */
enum class BenkKlagebehandlingStatus {
    KLAR_TIL_BEHANDLING,
    UNDER_BEHANDLING,
    KLAR_TIL_FERDIGSTILLING,
}

/**
 * Meldekortfanen samler både meldekortbehandlinger saksbehandler har startet, og meldekort fra bruker som venter på behandling.
 * Typen vises som radens kategori.
 * Om meldekortene er første innsending eller korrigering, telles per rad i [BenkMeldekort].
 */
enum class BenkMeldekortType {
    MELDEKORTBEHANDLING,

    /** Benken samler brukers ventende meldekort på én rad per sak, både første innsendinger og korrigeringer. */
    UBEHANDLET_MELDEKORT,

    /**
     * Midlertidig kategori for korrigeringer den gamle benk-regelen feilaktig regnet som behandlet.
     * Se V289, som markerer dem.
     * TODO: Fjernes når alle de markerte meldekortene er kontrollert.
     */
    MELDEKORT_TIL_ETTERKONTROLL,
}

/**
 * Typene meldekortfanen kan filtreres på.
 * En rad med både første innsendinger og korrigeringer hører til begge de to typene.
 * Rader til etterkontroll hører bare til [MELDEKORT_TIL_ETTERKONTROLL], selv om de også har første innsendinger eller korrigeringer.
 */
enum class BenkMeldekortTypefilter {
    FØRSTE_INNSENDING,
    KORRIGERING,

    /** TODO: Fjernes sammen med [BenkMeldekortType.MELDEKORT_TIL_ETTERKONTROLL]. */
    MELDEKORT_TIL_ETTERKONTROLL,
}

/**
 * Tilbakekreving har en egen saksbehandlingsflyt, og derfor egne statuser.
 * Speiler tilbakekrevingens statuser uten de avsluttede behandlingene, og skiller «til» fra «under» på om noen har tatt behandlingen.
 */
enum class BenkTilbakekrevingStatus {
    OPPRETTET,
    TIL_FORHÅNDSVARSEL,
    UNDER_FORHÅNDSVARSLING,
    TIL_BEHANDLING,
    UNDER_BEHANDLING,
    TIL_GODKJENNING,
    UNDER_GODKJENNING,
}

enum class BenkTilbakekrevingKilde {
    RAMMEVEDTAK,
    MELDEKORT,
}
