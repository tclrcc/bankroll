package fr.tclrcc.bankroll.capture;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import fr.tclrcc.bankroll.capture.domaine.MotLu;

/**
 * Un appel à Tesseract, dans un processus séparé : l'image entre par stdin, les mots sortent par stdout (TSV). Rien
 * n'est écrit sur disque et toute la mémoire est rendue à la fin.
 */
final class ProcessusTesseract {

    private static final List<String> ARGUMENTS = List.of("stdin", "stdout", "-l", "fra", "--psm", "11", "tsv");
    /** Niveau « mot » du TSV de Tesseract. */
    private static final String NIVEAU_MOT = "5";
    private static final int COLONNES = 12;

    private final List<String> commande;
    private final Duration delai;

    ProcessusTesseract(List<String> commande, Duration delai) {
        this.commande = new ArrayList<>(commande);
        this.commande.addAll(ARGUMENTS);
        this.delai = delai;
    }

    List<MotLu> lire(byte[] image) {
        ProcessBuilder constructeur = new ProcessBuilder(commande).redirectError(ProcessBuilder.Redirect.DISCARD);
        // Un seul cœur : même temps mesuré avec 4, et le VPS est partagé.
        constructeur.environment().put("OMP_THREAD_LIMIT", "1");
        Process processus;
        try {
            processus = constructeur.start();
        } catch (IOException e) {
            throw new LectureIndisponibleException("Tesseract est introuvable sur le serveur.", e);
        }
        try {
            // Écriture et lecture en parallèle : sinon chacun peut attendre l'autre quand un tampon est plein.
            CompletableFuture<Void> envoi = CompletableFuture.runAsync(() -> ecrire(processus, image),
                    Thread::startVirtualThread);
            CompletableFuture<byte[]> sortie = CompletableFuture.supplyAsync(() -> lireSortie(processus),
                    Thread::startVirtualThread);
            if (!processus.waitFor(delai.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new LectureIndisponibleException("La lecture de la capture a pris trop de temps.");
            }
            if (processus.exitValue() != 0) {
                throw new LectureIndisponibleException(
                        "Tesseract s'est arrêté en erreur (code " + processus.exitValue() + ").");
            }
            envoi.get();
            return mots(new String(sortie.get(), StandardCharsets.UTF_8));
        } catch (ExecutionException e) {
            throw new LectureIndisponibleException("L'échange avec Tesseract a échoué.", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LectureIndisponibleException("La lecture de la capture a été interrompue.", e);
        } finally {
            processus.descendants().forEach(ProcessHandle::destroyForcibly);
            processus.destroyForcibly();
        }
    }

    private static void ecrire(Process processus, byte[] image) {
        try (OutputStream entree = processus.getOutputStream()) {
            entree.write(image);
        } catch (IOException e) {
            // Tesseract s'est arrêté avant d'avoir tout lu : son code de sortie est contrôlé ensuite.
        }
    }

    private static byte[] lireSortie(Process processus) {
        try {
            return processus.getInputStream().readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Colonnes : level, page, block, par, line, word, left, top, width, height, conf, text. */
    static List<MotLu> mots(String tsv) {
        List<MotLu> mots = new ArrayList<>();
        for (String ligne : tsv.split("\\R")) {
            String[] c = ligne.split("\t", COLONNES);
            if (c.length == COLONNES && c[0].equals(NIVEAU_MOT) && !c[11].isBlank()) {
                // Confiance « 96.847237 » : la partie entière suffit.
                mots.add(new MotLu(c[11].strip(), Integer.parseInt(c[6]), Integer.parseInt(c[7]),
                        Integer.parseInt(c[8]), Integer.parseInt(c[9]), Integer.parseInt(c[10].split("\\.")[0])));
            }
        }
        return mots;
    }
}
