package ma.medvision.review.service;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Petites aides pour agir APRÈS la fin de la transaction en cours. */
final class Transactions {

    private Transactions() {
    }

    /** Exécuté seulement si la transaction est validée (COMMIT) : on n'annonce jamais ce qui n'est pas enregistré. */
    static void apresValidation(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /** Exécuté seulement si la transaction est annulée (ROLLBACK) : pour nettoyer MinIO. */
    static void apresAnnulation(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    action.run();
                }
            }
        });
    }
}
