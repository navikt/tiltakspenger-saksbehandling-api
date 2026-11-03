package no.nav.tiltakspenger.saksbehandling.behandling.domene

enum class ManueltBehandlesGrunn {
    SOKNAD_HAR_ANDRE_YTELSER,
    SOKNAD_HAR_LAGT_TIL_BARN_MANUELT,
    SOKNAD_BARN_UTENFOR_EOS,

    /**
     * Settes ikke lenger, siden barnetillegget periodiseres mot barnets rett.
     * Beholdes fordi den er lagret på eldre behandlinger.
     */
    SOKNAD_BARN_FYLLER_16_I_SOKNADSPERIODEN,

    /**
     * Settes ikke lenger, siden barnetillegget periodiseres mot barnets rett.
     * Beholdes fordi den er lagret på eldre behandlinger.
     */
    SOKNAD_BARN_FODT_I_SOKNADSPERIODEN,
    SOKNAD_HAR_KVP,
    SOKNAD_INTRO,
    SOKNAD_INSTITUSJONSOPPHOLD,

    /** Bruker har søkt barnetillegg for flere barn enn det kan gis barnetillegg for, se [no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV2.MAKS_ANTALL_BARN]. */
    SOKNAD_FOR_MANGE_BARN,

    SAKSOPPLYSNING_FANT_IKKE_TILTAK,
    SAKSOPPLYSNING_TILTAK_MANGLER_PERIODE,
    SAKSOPPLYSNING_TILTAK_MANGLER_DELTAKELSESMENGDE,
    SAKSOPPLYSNING_TILTAK_MER_ENN_FEM_DAGER_PER_UKE,
    SAKSOPPLYSNING_DELTIDSTILTAK_UTEN_DAGER_PER_UKE,
    SAKSOPPLYSNING_OVERLAPPENDE_TILTAK,
    SAKSOPPLYSNING_MINDRE_ENN_14_DAGER_MELLOM_TILTAK_OG_SOKNAD,

    /** Bruker har lønnstilskudd i perioden som behandles, som fratar rett til tiltakspenger. */
    SAKSOPPLYSNING_HAR_LONNSTILSKUDD,

    /**
     * Bruker har et annet tiltak enn lønnstilskudd i perioden som behandles, som fratar rett til tiltakspenger.
     * Alle tiltak som fratar rett er i dag lønnstilskudd, så denne er forberedt på at det kommer flere typer.
     */
    SAKSOPPLYSNING_HAR_TILTAK_SOM_FRATAR_RETT,
    SAKSOPPLYSNING_ULIK_TILTAKSPERIODE,
    SAKSOPPLYSNING_HAR_IKKE_DELTATT_PA_TILTAK,
    SAKSOPPLYSNING_ANDRE_YTELSER,
    SAKSOPPLYSNING_VEDTAK_I_ARENA,

    /** Bruker har dagpenger som overlapper søknadsperioden, utvidet med 31 dager bakover. */
    SAKSOPPLYSNING_DAGPENGER,
    SAKSOPPLYSNING_MANGLER_FULLSTENDIG_PERIODE,

    STANS_FANT_IKKE_TILTAKSDELTAKELSE,
    STANS_DELTAKELSEN_ER_IKKE_AVSLUTTET,
    STANS_DELTAKELSEN_MANGLER_SLUTTDATO,
    STANS_SLUTTDATO_ER_IKKE_PASSERT,
    STANS_INGEN_INNVILGEDE_DAGER_ETTER_SLUTTDATO,
    STANS_INGEN_INNVILGEDE_DAGER_ETTER_SISTE_UTBETALING,
    STANS_ANDRE_DELTAKELSER_INNVILGET_ETTER_SLUTTDATO,

    /** Saken har perioder innvilget som reversert opphør fra stansdatoen, som ikke skal stanses automatisk. */
    STANS_REVERSERT_OPPHOR_ETTER_SLUTTDATO,
    STANS_UTBETALING_SIMULERING_MANGLER,
    STANS_UTBETALING_STOTTER_IKKE_FEILUTBETALING,
    STANS_UTBETALING_STOTTER_IKKE_JUSTERING,
    STANS_UTBETALING_KONTROLLSIMULERING_HAR_ENDRINGER,
    STANS_KAN_IKKE_FYLLES_UT,
    STANS_UGYLDIGE_MELDEPERIODER_FOR_HELG,
    STANS_KAN_IKKE_SENDES_TIL_BESLUTNING,

    FORLENGELSE_FANT_IKKE_GJELDENDE_VEDTAK,
    FORLENGELSE_VEDTAKET_ER_STANSET_ELLER_OPPHORT,
    FORLENGELSE_INNVILGELSEN_SLUTTER_FOR_DELTAKELSEN,
    FORLENGELSE_FANT_IKKE_TILTAKSDELTAKELSE,
    FORLENGELSE_DELTAKELSEN_HAR_UGYLDIG_STATUS,
    FORLENGELSE_TILTAKET_GIR_IKKE_RETT,
    FORLENGELSE_DELTAKELSEN_MANGLER_SLUTTDATO,
    FORLENGELSE_SLUTTDATO_ER_IKKE_ETTER_INNVILGELSEN,
    FORLENGELSE_ENDRET_STARTDATO,

    /**
     * Deltakelsesmengden er endret samtidig med forlengelsen.
     * Vi vet ikke fra hvilken dato endringen gjelder, så den kan også gjelde perioden som allerede er innvilget.
     */
    FORLENGELSE_ENDRET_DELTAKELSESMENGDE,

    /**
     * Vedtaket har barnetillegg, men det kan ikke periodiseres ut fra barna i søknaden.
     * Enten finnes ingen innvilget søknad for deltakelsen, søknaden gir et annet antall barn enn vedtaket, eller den gir nye barn i forlengelsen.
     */
    FORLENGELSE_KAN_IKKE_UTLEDE_BARNETILLEGG,

    /**
     * Forlengelsen overlapper et annet vedtak som innvilger, eller en stans eller et opphør som også gjelder tiltaksdeltakelsen som forlenges.
     * En stans eller et opphør av andre tiltaksdeltakelser gir ikke denne grunnen.
     */
    FORLENGELSE_OVERLAPPER_ANDRE_VEDTAK,
    FORLENGELSE_OVERLAPPENDE_TILTAK,

    /**
     * Det gjeldende vedtaket innvilget også andre tiltaksdeltakelser på siste innvilgede dag, med felles antall dager per meldeperiode.
     * Vi vet ikke hvor mange av dagene som gjaldt deltakelsen som forlenges, så saksbehandler må vurdere antall dager.
     */
    FORLENGELSE_FLERE_TILTAK_I_GJELDENDE_VEDTAK,
    FORLENGELSE_ANDRE_YTELSER,
    FORLENGELSE_VEDTAK_I_ARENA,

    /** Bruker har dagpenger som overlapper forlengelsen, utvidet med 31 dager bakover. */
    FORLENGELSE_DAGPENGER,
    FORLENGELSE_UTBETALING_SIMULERING_MANGLER,
    FORLENGELSE_UTBETALING_STOTTER_IKKE_FEILUTBETALING,
    FORLENGELSE_UTBETALING_STOTTER_IKKE_JUSTERING,
    FORLENGELSE_UTBETALING_KONTROLLSIMULERING_HAR_ENDRINGER,
    FORLENGELSE_KAN_IKKE_FYLLES_UT,
    FORLENGELSE_UGYLDIGE_MELDEPERIODER_FOR_HELG,
    FORLENGELSE_KAN_IKKE_SENDES_TIL_BESLUTNING,

    /** Tiltaksdeltakelsen som har fått ny sluttdato, er ikke lenger innvilget i noe gjeldende vedtak. */
    OMGJORING_DELTAKELSEN_ER_IKKE_INNVILGET,

    /** Et vedtak som gjelder i vedtaksperioden til omgjøringen, gjelder også utenfor den, slik at bare deler av det ville blitt omgjort. */
    OMGJORING_OMGJOR_DELER_AV_VEDTAK,

    /** Vedtaksperioden til omgjøringen går over dager uten vedtak, som ikke kan opphøres. */
    OMGJORING_VEDTAKSPERIODEN_HAR_DAGER_UTEN_VEDTAK,
    OMGJORING_FANT_IKKE_TILTAKSDELTAKELSE,
    OMGJORING_DELTAKELSEN_HAR_IKKE_STATUS_DELTAR,
    OMGJORING_TILTAKET_GIR_IKKE_RETT,
    OMGJORING_DELTAKELSEN_MANGLER_SLUTTDATO,
    OMGJORING_SLUTTDATO_ER_IKKE_FOR_INNVILGELSEN_SLUTTER,

    /** Ny sluttdato er ikke innvilget for deltakelsen, f.eks. fordi den er før deltakelsen er innvilget eller i en stans. */
    OMGJORING_SLUTTDATO_ER_IKKE_INNVILGET,
    OMGJORING_ENDRET_STARTDATO,
    OMGJORING_ENDRET_DELTAKELSESMENGDE,

    /** De oppdaterte saksopplysningene endrer innvilgelsen av andre deltakelser enn den som har fått ny sluttdato. */
    OMGJORING_ANDRE_ENDRINGER_I_TILTAKSDELTAKELSENE,

    /**
     * Deltakelsen er innvilget sammen med andre tiltaksdeltakelser etter ny sluttdato, med felles antall dager per meldeperiode.
     * Vi vet ikke hvor mange av dagene som gjaldt de andre deltakelsene, så saksbehandler må vurdere antall dager.
     */
    OMGJORING_AVKORTER_PERIODE_MED_FLERE_TILTAK,

    /** Vedtaksperioden til omgjøringen har perioder innvilget som reversert opphør, som ikke skal omgjøres automatisk. */
    OMGJORING_HAR_REVERSERT_OPPHOR,
    OMGJORING_UTBETALING_SIMULERING_MANGLER,
    OMGJORING_UTBETALING_STOTTER_IKKE_FEILUTBETALING,
    OMGJORING_UTBETALING_STOTTER_IKKE_JUSTERING,
    OMGJORING_UTBETALING_KONTROLLSIMULERING_HAR_ENDRINGER,
    OMGJORING_KAN_IKKE_FYLLES_UT,
    OMGJORING_UGYLDIGE_MELDEPERIODER_FOR_HELG,
    OMGJORING_KAN_IKKE_SENDES_TIL_BESLUTNING,

    ANNET_APEN_BEHANDLING,
    ANNET_VEDTAK_FOR_SAMME_PERIODE,
    ANNET_HAR_SOKT_FOR_SENT,
    ANNET_ER_UNDER_18_I_SOKNADSPERIODEN,
}
