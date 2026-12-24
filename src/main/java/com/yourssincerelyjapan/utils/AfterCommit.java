package com.yourssincerelyjapan.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** For emails about a change: they go out once it is really saved, and not at all if the saving fails. */
public final class AfterCommit {

    private static final Logger LOGGER = LoggerFactory.getLogger(AfterCommit.class);

    private AfterCommit() {
    }

    /** At once if there is no transaction. The transaction is over by then, so read what the email says before. */
    public static void send(Runnable email) {

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            email.run();
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    email.run();
                } catch (TaskRejectedException e) {
                    // The change is saved, so its page must not say it failed.
                    LOGGER.warn("The site is stopping: an email about a saved change was not sent");
                }
            }
        });
    }
}
