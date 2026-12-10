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
 * Typen vises per rad, mens filteret bare skiller på [kategori].
 */
enum class BenkMeldekortType(val kategori: BenkMeldekortKategori) {
    MELDEKORTBEHANDLING(BenkMeldekortKategori.MELDEKORT_OG_BEHANDLINGER),
    INNSENDT_MELDEKORT(BenkMeldekortKategori.MELDEKORT_OG_BEHANDLINGER),
    KORRIGERT_MELDEKORT(BenkMeldekortKategori.MELDEKORT_OG_BEHANDLINGER),

    /** Benken samler brukers ventende meldekort på én rad per sak, og denne typen er raden med både innsendte og korrigerte meldekort. */
    INNSENDT_OG_KORRIGERT_MELDEKORT(BenkMeldekortKategori.MELDEKORT_OG_BEHANDLINGER),

    /**
     * Midlertidig kategori for korrigeringer den gamle benk-regelen feilaktig regnet som behandlet.
     * Se V289, som markerer dem.
     * TODO: Fjernes når alle de markerte meldekortene er kontrollert.
     */
    MELDEKORT_TIL_ETTERKONTROLL(BenkMeldekortKategori.MELDEKORT_TIL_ETTERKONTROLL),
}

/**
 * Kategoriene meldekortfanen kan filtreres på, ut fra radens type.
 * Filteret finnes bare for å skille ut meldekortene til etterkontroll.
 * TODO: Fjernes sammen med [BenkMeldekortType.MELDEKORT_TIL_ETTERKONTROLL].
 */
enum class BenkMeldekortKategori {
    MELDEKORT_OG_BEHANDLINGER,
    MELDEKORT_TIL_ETTERKONTROLL,
    ;

    val typer: List<BenkMeldekortType> get() = BenkMeldekortType.entries.filter { it.kategori == this }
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
