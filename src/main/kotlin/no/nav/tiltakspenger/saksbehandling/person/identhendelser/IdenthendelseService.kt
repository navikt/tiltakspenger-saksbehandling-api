package no.nav.tiltakspenger.saksbehandling.person.identhendelser

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.person.pdl.aktor.v2.Aktor
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.person.Identtype
import no.nav.tiltakspenger.saksbehandling.person.Personident
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.infra.repo.IdenthendelseDb
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.infra.repo.IdenthendelseRepository
import no.nav.tiltakspenger.saksbehandling.person.toPersonident
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import java.util.UUID

// TODO: Fila står i whitelisten til GenererteWiretyperKonsistTest fordi servicen tar imot Avro-typen `Aktor` fra PDL.
//  Unntaket er ikke målet: servicen skal se vår egen modell, ikke kildens skjema.
//  Fiksen henger sammen med at vertikalen mangler en domenetype — `IdenthendelseDb` går i dag helt inn i servicen — så oversettingen legges i AktorV2Consumer samtidig som den domenetypen kommer på plass.
class IdenthendelseService(
    private val sakRepo: SakRepo,
    private val identhendelseRepository: IdenthendelseRepository,
    private val tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    private val log = KotlinLogging.logger { }

    fun behandleIdenthendelse(aktor: Aktor) {
        try {
            val personidenter = aktor.identifikatorer.map { it.toPersonident() }
            val gjeldendeIdent = finnGjeldendeIdent(personidenter) ?: return
            val nyttFnr = Fnr.tryFromString(gjeldendeIdent.ident)
            if (nyttFnr == null) {
                Sikkerlogg.error { "Ny ident er ikke gyldig fnr: ${gjeldendeIdent.ident}" }
                throw IllegalArgumentException("Ny ident må være gyldig fnr")
            }

            val identOgSakMap = mutableMapOf<Fnr, Sak>()
            personidenter.filter { it.historisk && it.identtype != Identtype.AKTORID }.forEach {
                val fnr = Fnr.tryFromString(it.ident) ?: return@forEach
                sakRepo.hentForFnr(fnr)?.let { identOgSakMap[fnr] = it }
            }

            val harSakForNyttFnr = sakRepo.hentForFnr(nyttFnr) != null
            if (harSakForNyttFnr) {
                log.warn { "Fant sak for nytt fnr" }
            }

            if (identOgSakMap.entries.size > 1 || (harSakForNyttFnr && identOgSakMap.entries.isNotEmpty())) {
                log.error { "Fant flere saker knyttet til samme nye fnr, kan ikke behandle identendringen. Se sikkerlogg for mer informasjon" }
                Sikkerlogg.error { "Fant flere saker knyttet til samme nye fnr, kan ikke behandle identendringen: $personidenter" }
                throw IllegalStateException("Fant flere saker knyttet til samme nye fnr, kan ikke behandle identendringen")
            }

            if (identOgSakMap.isNotEmpty() && !tillaterIdent(nyttFnr)) {
                log.debug { "Forkaster identhendelse fordi den nye identen ikke er tillatt i miljøet." }
                return
            }

            identOgSakMap.entries.forEach {
                val fnr = it.key
                val sak = it.value
                val identhendelseDb = IdenthendelseDb(
                    id = UUID.randomUUID(),
                    gammeltFnr = fnr,
                    nyttFnr = nyttFnr,
                    personidenter = personidenter,
                    sakId = sak.id,
                    produsertHendelse = null,
                    oppdatertDatabase = null,
                )
                identhendelseRepository.lagre(identhendelseDb)
                log.info { "Lagret identhendelse med id ${identhendelseDb.id}" }
            }
        } catch (e: Exception) {
            log.error(e) { "Noe gikk galt ved håndtering av identhendelse" }
            throw e
        }
    }

    private fun finnGjeldendeIdent(personidenter: List<Personident>): Personident? {
        val gjeldendeIdent = personidenter.firstOrNull {
            !it.historisk && it.identtype == Identtype.FOLKEREGISTERIDENT
        } ?: personidenter.firstOrNull {
            !it.historisk && it.identtype == Identtype.NPID
        }
        if (gjeldendeIdent == null) {
            log.warn { "Kan ikke behandle identhendelse uten gjeldende ident, se sikkerlogg for mer informasjon" }
            Sikkerlogg.warn { "Kan ikke behandle identhendelse uten gjeldende ident: $personidenter" }
        }
        return gjeldendeIdent
    }
}
