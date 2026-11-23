package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One accepted submission receipt as reported by SubmissionReceipt96. The receipt sequence is
 * strictly increasing per ticket, and the use window addresses SubmittedResourceUse96 rows.
 */
public final class RenderingSubmissionReceipt {
    private final long m_receipt_sequence;
    private final long m_batch_identifier;
    private final CompletionToken m_completion_token;
    private final ExecutionIdentity m_execution_identity;
    private final int m_first_use;
    private final int m_use_count;

    RenderingSubmissionReceipt(long receiptSequence, long batchIdentifier,
                               CompletionToken completionToken,
                               ExecutionIdentity executionIdentity, int firstUse, int useCount) {
        m_receipt_sequence = receiptSequence;
        m_batch_identifier = batchIdentifier;
        m_completion_token = Objects.requireNonNull(completionToken, "completionToken");
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_first_use = firstUse;
        m_use_count = useCount;
    }

    public long getReceiptSequence() {
        return m_receipt_sequence;
    }

    public long getBatchIdentifier() {
        return m_batch_identifier;
    }

    public CompletionToken getCompletionToken() {
        return m_completion_token;
    }

    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    public int getFirstUse() {
        return m_first_use;
    }

    public int getUseCount() {
        return m_use_count;
    }
}
