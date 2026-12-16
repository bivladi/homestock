# 3. Deliver events from a Postgres outbox over HTTP, without a broker

Status: accepted · 2026-12-16

## Context

Java must tell the Python service about events such as low stock or items about to expire. An event must not be lost when Python is down, and must not be sent for a change that was rolled back. We expect few events and have one consumer.

## Decision

Java stores each event in Postgres in the same transaction as the change, using the event publication registry of Spring Modulith. A dispatcher then sends it to Python over HTTP and retries until it succeeds. Python records the ids of events it has handled, so a repeated delivery has no effect.

## Alternatives considered

- **Kafka or RabbitMQ**: built for this, with replay and many consumers. Rejected because it is one more system to run, secure and back up on one machine, for one consumer. It would not remove the outbox either, since writing to a database and a broker is still two separate steps.
- **Calling Python directly after the change**: the simplest code. Rejected because an event is lost when Python is down or Java stops between the two steps.
- **Python asking Java for changes regularly**: no dispatcher needed. Rejected because it either adds delay or asks mostly for nothing, and Java would still have to store what changed.

## Consequences

- Events are as reliable as the database, with nothing more to run.
- Events may arrive twice or out of order, so every consumer must cope with both.
- A second consumer needs changes in Java, because the dispatcher knows its target.
- Old events cannot be replayed once they are cleaned up.
- Look at this again with a second consumer, much higher volume or a need for replay.
