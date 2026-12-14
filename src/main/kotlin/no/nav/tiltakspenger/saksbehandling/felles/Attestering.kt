package no.nav.tiltakspenger.saksbehandling.felles

import no.nav.tiltakspenger.libs.common.NonBlankString
import java.time.LocalDateTime

sealed interface Attestering {
    val id: AttesteringId
    val status: Attesteringsstatus
    val tidspunkt: LocalDateTime
    val utførtAv: String

    fun isGodkjent() = status == Attesteringsstatus.GODKJENT

    fun isUnderkjent() = status == Attesteringsstatus.SENDT_TILBAKE

    data class SendtTilBeslutning(
        override val id: AttesteringId = AttesteringId.random(),
        override val tidspunkt: LocalDateTime,
        override val utførtAv: String,
        val meldingTilBeslutter: NonBlankString?,
    ) : Attestering {
        override val status = Attesteringsstatus.SENDT_TIL_BESLUTNING
    }

    data class SendtTilbake(
        override val id: AttesteringId = AttesteringId.random(),
        override val tidspunkt: LocalDateTime,
        override val utførtAv: String,
        val meldingTilSaksbehandler: NonBlankString?,
    ) : Attestering {
        override val status = Attesteringsstatus.SENDT_TILBAKE
    }

    data class Godkjent(
        override val id: AttesteringId = AttesteringId.random(),
        override val tidspunkt: LocalDateTime,
        override val utførtAv: String,
        val meldingTilSaksbehandler: NonBlankString?,
    ) : Attestering {
        override val status = Attesteringsstatus.GODKJENT
    }
}

enum class Attesteringsstatus {
    GODKJENT,
    SENDT_TILBAKE,
    SENDT_TIL_BESLUTNING,
}

data class Attesteringer(
    private val attesteringer: List<Attestering>,
) : List<Attestering> by attesteringer {

    fun erGodkjent(): Boolean = this.lastOrNull()?.isGodkjent() ?: false

    fun erUnderkjent(): Boolean = this.lastOrNull()?.isUnderkjent() ?: false

    fun harVærtSendtTilbake(): Boolean = this.any { it is Attestering.SendtTilbake }

    fun harGodkjenning(): Boolean = this.any { it is Attestering.Godkjent }

    fun leggTil(attestering: Attestering): Attesteringer {
        require(this.lastOrNull()?.tidspunkt?.isAfter(attestering.tidspunkt) != true) {
            "Den nye attesteringen kan ikke være før den siste attesteringen"
        }
        return Attesteringer(attesteringer + attestering)
    }

    init {
        require(attesteringer.sortedBy { it.tidspunkt } == attesteringer) {
            "Attesteringene må være sortert etter tidspunkt"
        }
        require(attesteringer.count { it is Attestering.Godkjent } <= 1) {
            "Kan ikke ha flere enn én godkjenning"
        }
        require(attesteringer.dropLast(1).none { it is Attestering.Godkjent }) {
            "En godkjenning må være siste attestering"
        }
        require(attesteringer.distinctBy { it.id } == attesteringer) {
            "Attesteringene kan ikke ha samme id"
        }
    }

    companion object {
        fun empty(): Attesteringer = Attesteringer(emptyList())
    }
}

fun List<Attestering>.toAttesteringer(): Attesteringer = Attesteringer(this.sortedBy { it.tidspunkt })
