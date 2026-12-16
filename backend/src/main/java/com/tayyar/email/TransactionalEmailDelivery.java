package com.tayyar.email;

import java.util.UUID;

/** Reports provider submission without exposing a recipient, content, or credentials in errors. */
public interface TransactionalEmailDelivery {
    enum Outcome { SENT, FAILED, SIMULATED }

    Outcome send(UUID deliveryId, String recipient, String subject, String text);
}
