package fr.tclrcc.bankroll.importjournal;

import java.util.List;
import java.util.Optional;

import fr.tclrcc.bankroll.commun.api.ServiceExterneException;

/** Lecture seule du journal Google Sheets (SPEC §7). Aucune écriture en V1. */
public interface JournalSheetsClient {

    /** Ce qui manque à la configuration (ID du Sheets, fichier du compte de service), ou vide si tout est là. */
    Optional<String> configurationManquante();

    /**
     * Lit {@code <onglet>!A2:AE} (valeurs brutes, dates en texte jj/mm/aaaa) : une liste par ligne, sans en-têtes.
     *
     * @throws ServiceExterneException si Google refuse ou ne répond pas
     */
    List<List<Object>> lirePlage();
}
