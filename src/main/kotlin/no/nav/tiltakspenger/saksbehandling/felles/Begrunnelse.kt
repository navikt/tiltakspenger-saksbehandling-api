package no.nav.tiltakspenger.saksbehandling.felles

import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.SaniterStringForPdfgen
import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning

// TODO - denne burde flyttes til libs

/** Maskerer begrunnelsesteksten i [toString] fordi fritekst fra saksbehandler kan inneholde personopplysninger. */
@JvmInline
value class Begrunnelse private constructor(
    private val nonBlankString: NonBlankString,
) : Personopplysning {
    val verdi: String get() = nonBlankString.value

    override fun begrunnelse(): String =
        "Fritekstbegrunnelse fra saksbehandler kan inneholde personopplysninger om bruker eller vedkommendes situasjon."

    /** Kan inneholde sensitiv informasjon, så vi ønsker ikke at denne havner tilfeldigvis i loggene. */
    override fun toString(): String {
        return "*****"
    }

    companion object {
        /** @return null dersom strengen er blank */
        fun create(verdi: String): Begrunnelse? {
            if (verdi.isBlank()) return null
            return Begrunnelse(NonBlankString.create(SaniterStringForPdfgen.saniterBeholdNewline(verdi)))
        }

        /** @return null dersom strengen er blank */
        fun String.toBegrunnelse(): Begrunnelse? = create(this)
    }
}
