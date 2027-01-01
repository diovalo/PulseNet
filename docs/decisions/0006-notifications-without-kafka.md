# 6. Notifications in the same transaction, no Kafka

**Status:** accepted

**Context.** Notifications must not get lost, must not appear for rolled-back actions, and should arrive live. A transactional outbox with Kafka was evaluated.

**Decision.** A synchronous listener writes the notification in the transaction of its cause. After the commit it is announced through Redis pub/sub to all instances, and the one that holds the recipient's WebSocket delivers it.

**Why no outbox and no Kafka.** An outbox makes sure that a message for *another* system is not lost. Here the consumer's result is a row in the *same* database, so writing it directly gives the same guarantee without a relay, retries and duplicate handling. The live push needs no guarantee, because clients fetch the stored notifications after every reconnect. Kafka would add a broker with its own memory needs and failure modes and would solve no present problem.

**When to reconsider.** As soon as something outside this database has to react reliably: e-mail or phone push, a separate search index, or an extracted service. `DomainEvent` is the place where an outbox writer would be attached.

**Consequences.** Creating the notification is part of the request (one statement). Mentions are limited to ten per post, so a request can never create many.
