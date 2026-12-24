package com.yourssincerelyjapan.utils;

import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class AfterCommitTest {

    private final List<String> steps = new ArrayList<>();
    private boolean commitFails;

    private final PlatformTransactionManager transactions = new AbstractPlatformTransactionManager() {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            if (commitFails) {
                throw new IllegalStateException("The database is gone");
            }
            steps.add("saved");
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    };

    private void change(Runnable email) {
        new TransactionTemplate(this.transactions).executeWithoutResult(status -> AfterCommit.send(email));
    }

    @Test
    void theEmailGoesOutOnceTheChangeIsSaved() {
        change(() -> this.steps.add("sent"));

        assertThat(this.steps).containsExactly("saved", "sent");
    }

    @Test
    void noEmailWhenTheSavingFails() {
        this.commitFails = true;

        assertThatIllegalStateException().isThrownBy(() -> change(() -> this.steps.add("sent")));
        assertThat(this.steps).isEmpty();
    }

    @Test
    void theChangeStandsWhenTheSiteIsStopping() {
        change(() -> { throw new TaskRejectedException("stopping"); });

        assertThat(this.steps).containsExactly("saved");
    }

    @Test
    void withoutATransactionAtOnce() {
        AfterCommit.send(() -> this.steps.add("sent"));

        assertThat(this.steps).containsExactly("sent");
    }
}
