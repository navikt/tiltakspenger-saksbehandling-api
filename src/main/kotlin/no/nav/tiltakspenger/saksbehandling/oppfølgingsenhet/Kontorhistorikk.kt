package no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet

import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.common.personopplysning.Stedsinformasjon
import no.nav.tiltakspenger.libs.httpklient.HttpKlientMetadata
import java.time.LocalDateTime

/**
 * Wrapper rundt hele kontorhistorikken for en ident.
 * Domenelogikk for å plukke ut "riktig" kontor for ulike formål bor her, slik at klienten kan returnere rådata uten å gjøre antakelser.
 */
data class Kontorhistorikk(
    val innslag: List<Kontorhistorikkinnslag>,
) {
    /**
     * Kontoret vi bruker som navkontor (oppfølgingsenhet) for personen.
     * ARBEIDSOPPFOLGING er førstevalg, med fallback til Arena og videre til geografisk tilknytning (samme prioritering som [KontorTilhørighet]).
     */
    fun nyesteAktuelleKontor(): Kontorhistorikkinnslag? =
        nyesteAvType(KontorType.ARBEIDSOPPFOLGING)
            ?: nyesteAvType(KontorType.ARENA)
            ?: nyesteAvType(KontorType.GEOGRAFISK_TILKNYTNING)

    private fun nyesteAvType(type: KontorType): Kontorhistorikkinnslag? =
        innslag.filter { it.kontorType == type }.maxByOrNull { it.endretTidspunkt }

    /**
     * Et enkelt innslag i kontorhistorikken til en ident.
     *
     * Siden vi utbetaler for perioder kan forskjellige meldeperioder høre til forskjellige kontorer, og [endretTidspunkt] gir oss det vi trenger for å avgjøre hvilket kontor som gjaldt når.
     */
    data class Kontorhistorikkinnslag(
        val kontorId: String,
        val kontorNavn: String?,
        val kontorType: KontorType,
        val endretTidspunkt: LocalDateTime,
    ) : Stedsinformasjon {
        fun tilNavkontor(): Navkontor = Navkontor(
            kontornummer = kontorId,
            kontornavn = kontorNavn,
        )

        override fun begrunnelse(): String =
            "Kontorhistorikkinnslaget inneholder Nav-kontornummer og kontornavn som kan røpe hvor brukeren bor."

        override fun toString(): String =
            "Kontorhistorikkinnslag(kontorId=****, kontorNavn=****, kontorType=$kontorType, endretTidspunkt=$endretTidspunkt)"
    }
}

/**
 * Kontorhistorikk pakket sammen med httpklient sin metadata for kallet.
 * [httpKlientMetadata] bærer rå request/response, headere, antall forsøk og timing, slik at vi kan logge eller lagre rådata ved behov.
 */
data class KontorhistorikkMedMetadata(
    val kontorhistorikk: Kontorhistorikk,
    val httpKlientMetadata: HttpKlientMetadata,
)
