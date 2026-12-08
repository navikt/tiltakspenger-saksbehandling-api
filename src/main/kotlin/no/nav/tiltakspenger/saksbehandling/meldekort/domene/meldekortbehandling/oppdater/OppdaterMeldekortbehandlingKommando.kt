package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater

import arrow.core.NonEmptyList
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.UtfyltMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode.OppdatertDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.Meldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.MeldekortDagStatusDTO
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Representerer en saksbehandler som fyller ut hele meldekortet, godkjenner, lagrer og eventuelt sender til beslutter.
 * Denne flyten vil bli annerledes for veileder og bruker.
 * Vi gjør ingen validering i denne klassen, det gjøres heller av [no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingManuell]
 *
 */
class OppdaterMeldekortbehandlingKommando(
    val sakId: SakId,
    val meldekortId: MeldekortId,
    val saksbehandler: Saksbehandler,
    /** Kan være tom, slik at saksbehandler kan lagre en behandling uten meldeperioder. */
    val meldeperioder: List<OppdatertMeldeperiode>,
    val begrunnelse: Begrunnelse?,
    val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
    val skalJournalføreVedtaksbrev: Boolean,
    val skalDistribuereVedtaksbrev: Boolean,
    val skalJournalføreNotat: Boolean,
    val prioritering: Prioritering?,
    /**
     * Når behandlingen sist ble endret i saksbehandlerens bilde av den.
     * Oppdateringen avvises dersom behandlingen er endret siden.
     * Null dersom klienten ikke sender den, og da sjekkes bare endringer gjort mens oppdateringen pågår.
     */
    val sistEndret: LocalDateTime?,
    val correlationId: CorrelationId,
) {
    /** Null dersom kommandoen ikke har noen meldeperioder. */
    val periode: Periode? = if (meldeperioder.isEmpty()) {
        null
    } else {
        Periode(meldeperioder.first().first().dag, meldeperioder.last().last().dag)
    }

    data class OppdatertMeldeperiode(
        val dager: NonEmptyList<OppdatertDag>,
        val kjedeId: MeldeperiodeKjedeId,
    ) : List<OppdatertDag> by dager {

        data class OppdatertDag(
            val dag: LocalDate,
            val status: Status,
        )

        val antallDagerMedDeltattEllerFravær: Int
            get() = count { MeldekortDag(dato = it.dag, status = it.status.tilMeldekortDagStatus()).harDeltattEllerFravær }

        fun tilUtfyltMeldeperiode(meldeperiode: Meldeperiode): UtfyltMeldeperiode {
            require(meldeperiode.kjedeId == kjedeId)

            return UtfyltMeldeperiode(
                this.map {
                    MeldekortDag(
                        dato = it.dag,
                        status = it.status.tilMeldekortDagStatus(),
                    )
                },
                meldeperiode,
            )
        }
    }

    /** En spesialisering av [MeldekortDagStatus].
     * Skal kun brukes i kontrakten mot frontend.
     * */
    enum class Status {
        DELTATT_UTEN_LØNN_I_TILTAKET,
        DELTATT_MED_LØNN_I_TILTAKET,
        FRAVÆR_SYK,
        FRAVÆR_SYKT_BARN,
        FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU,
        FRAVÆR_GODKJENT_AV_NAV,
        FRAVÆR_ANNET,
        IKKE_TILTAKSDAG,
        IKKE_BESVART,

        /** Vi tar i mot [IKKE_RETT_TIL_TILTAKSPENGER] siden det er det saksbehandler ser/sender inn, men vi vil validere at dagen matcher med meldekortutkastet. */
        IKKE_RETT_TIL_TILTAKSPENGER,
        ;

        fun girRett() = IKKE_RETT_TIL_TILTAKSPENGER != this

        fun tilMeldekortDagStatus() = when (this) {
            DELTATT_UTEN_LØNN_I_TILTAKET -> MeldekortDagStatus.DELTATT_UTEN_LØNN_I_TILTAKET
            DELTATT_MED_LØNN_I_TILTAKET -> MeldekortDagStatus.DELTATT_MED_LØNN_I_TILTAKET
            FRAVÆR_SYK -> MeldekortDagStatus.FRAVÆR_SYK
            FRAVÆR_SYKT_BARN -> MeldekortDagStatus.FRAVÆR_SYKT_BARN
            FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU -> MeldekortDagStatus.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU
            FRAVÆR_GODKJENT_AV_NAV -> MeldekortDagStatus.FRAVÆR_GODKJENT_AV_NAV
            FRAVÆR_ANNET -> MeldekortDagStatus.FRAVÆR_ANNET
            IKKE_TILTAKSDAG -> MeldekortDagStatus.IKKE_TILTAKSDAG
            IKKE_RETT_TIL_TILTAKSPENGER -> MeldekortDagStatus.IKKE_RETT_TIL_TILTAKSPENGER
            IKKE_BESVART -> MeldekortDagStatus.IKKE_BESVART
        }
    }
}

fun MeldekortDagStatusDTO.tilOppdaterKommandoStatus(): OppdaterMeldekortbehandlingKommando.Status {
    return when (this) {
        MeldekortDagStatusDTO.DELTATT_UTEN_LØNN_I_TILTAKET -> OppdaterMeldekortbehandlingKommando.Status.DELTATT_UTEN_LØNN_I_TILTAKET
        MeldekortDagStatusDTO.DELTATT_MED_LØNN_I_TILTAKET -> OppdaterMeldekortbehandlingKommando.Status.DELTATT_MED_LØNN_I_TILTAKET
        MeldekortDagStatusDTO.FRAVÆR_SYK -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_SYK
        MeldekortDagStatusDTO.FRAVÆR_SYKT_BARN -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_SYKT_BARN
        MeldekortDagStatusDTO.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU
        MeldekortDagStatusDTO.FRAVÆR_GODKJENT_AV_NAV -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_GODKJENT_AV_NAV
        MeldekortDagStatusDTO.FRAVÆR_ANNET -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_ANNET
        MeldekortDagStatusDTO.IKKE_TILTAKSDAG -> OppdaterMeldekortbehandlingKommando.Status.IKKE_TILTAKSDAG
        MeldekortDagStatusDTO.IKKE_RETT_TIL_TILTAKSPENGER -> OppdaterMeldekortbehandlingKommando.Status.IKKE_RETT_TIL_TILTAKSPENGER
        MeldekortDagStatusDTO.IKKE_BESVART -> OppdaterMeldekortbehandlingKommando.Status.IKKE_BESVART
    }
}
