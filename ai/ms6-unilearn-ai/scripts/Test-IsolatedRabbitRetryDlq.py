"""Exercise RabbitMQ retry behavior only against the isolated demo broker."""

from __future__ import annotations

import asyncio
import os
import time
from uuid import uuid4

import aio_pika
from aio_pika import DeliveryMode, ExchangeType, Message
from pamqp.commands import Basic


HOST = os.getenv("MS6_RABBITMQ_HOST", "127.0.0.1")
PORT = int(os.getenv("MS6_RABBITMQ_PORT", "5675"))
USER = os.getenv("MS6_RABBITMQ_USER", "")
PASSWORD = os.getenv("MS6_RABBITMQ_PASSWORD", "")
VHOST = os.getenv("MS6_RABBITMQ_VIRTUAL_HOST", "/")
RETRY_TTL_MS = 1000


async def _get(queue: aio_pika.abc.AbstractQueue) -> aio_pika.abc.AbstractIncomingMessage:
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        message = await queue.get(fail=False)
        if message is not None:
            return message
        await asyncio.sleep(0.1)
    raise RuntimeError("Timed out waiting for an isolated test message")


async def validate() -> None:
    host_mode = HOST in {"127.0.0.1", "localhost"} and PORT == 5675
    compose_mode = (
        HOST == "rabbitmq-validation"
        and PORT == 5672
        and os.getenv("MS6_VALIDATION_ISOLATED_BROKER") == "1"
    )
    if not (host_mode or compose_mode):
        raise SystemExit("Refusing to publish: use only the isolated demo broker")
    if not USER or not PASSWORD:
        raise SystemExit("Set the isolated validation broker credentials in the process environment")

    connection = await aio_pika.connect_robust(
        host=HOST,
        port=PORT,
        login=USER,
        password=PASSWORD,
        virtualhost=VHOST,
        timeout=5,
    )
    try:
        channel = await connection.channel(publisher_confirms=True)
        run_id = uuid4().hex[:12]
        prefix = f"unilearn.ms6.validation.{run_id}"
        task_exchange_name = f"{prefix}.tasks"
        retry_exchange_name = f"{prefix}.retry"
        dlx_name = f"{prefix}.dlx"
        task_queue_name = f"{prefix}.task"
        retry_queue_name = f"{prefix}.retry"
        dlq_name = f"{prefix}.dlq"
        task_routing_key = f"{run_id}.task"
        retry_routing_key = f"{run_id}.retry"
        dlq_routing_key = f"{run_id}.failed"

        task_exchange = await channel.declare_exchange(
            task_exchange_name, ExchangeType.DIRECT, durable=True
        )
        retry_exchange = await channel.declare_exchange(
            retry_exchange_name, ExchangeType.DIRECT, durable=True
        )
        dlx = await channel.declare_exchange(dlx_name, ExchangeType.DIRECT, durable=True)
        task_queue = await channel.declare_queue(
            task_queue_name,
            durable=True,
            arguments={
                "x-dead-letter-exchange": retry_exchange_name,
                "x-dead-letter-routing-key": retry_routing_key,
            },
        )
        retry_queue = await channel.declare_queue(
            retry_queue_name,
            durable=True,
            arguments={
                "x-message-ttl": RETRY_TTL_MS,
                "x-dead-letter-exchange": task_exchange_name,
                "x-dead-letter-routing-key": task_routing_key,
            },
        )
        dlq = await channel.declare_queue(dlq_name, durable=True)
        await task_queue.bind(task_exchange, routing_key=task_routing_key)
        await retry_queue.bind(retry_exchange, routing_key=retry_routing_key)
        await dlq.bind(dlx, routing_key=dlq_routing_key)

        body = f"isolated-validation:{run_id}".encode()
        published = await task_exchange.publish(
            Message(
                body=body,
                content_type="text/plain",
                delivery_mode=DeliveryMode.PERSISTENT,
                message_id=run_id,
            ),
            routing_key=task_routing_key,
            mandatory=True,
            timeout=5,
        )
        if not isinstance(published, Basic.Ack):
            raise AssertionError("Isolated publisher confirm was not ACK")

        first_delivery = await _get(task_queue)
        if first_delivery.body != body:
            raise AssertionError("First delivery did not match the synthetic test message")
        started = time.monotonic()
        await first_delivery.nack(requeue=False)

        retried = await _get(task_queue)
        retry_delay = time.monotonic() - started
        if retried.body != body:
            raise AssertionError("TTL retry delivery did not match the synthetic test message")
        if retry_delay < 0.8:
            raise AssertionError(f"Retry arrived too early: {retry_delay:.3f}s")
        if not (retried.headers or {}).get("x-death"):
            raise AssertionError("Retry delivery has no RabbitMQ x-death history")

        dlq_message = Message(
            body=retried.body,
            content_type="text/plain",
            delivery_mode=DeliveryMode.PERSISTENT,
            message_id=run_id,
            headers={"failureReason": "isolated_validation_exhausted"},
        )
        dlq_confirmation = await dlx.publish(
            dlq_message,
            routing_key=dlq_routing_key,
            mandatory=True,
            timeout=5,
        )
        if not isinstance(dlq_confirmation, Basic.Ack):
            await retried.nack(requeue=True)
            raise AssertionError("DLQ publisher confirm was not ACK")
        await retried.ack()

        dead_letter = await _get(dlq)
        if dead_letter.body != body:
            raise AssertionError("DLQ payload did not match the synthetic test message")
        if (dead_letter.headers or {}).get("failureReason") != "isolated_validation_exhausted":
            raise AssertionError("DLQ failure reason header is missing")
        await dead_letter.ack()

        print(
            "PASS isolated RabbitMQ: persistent publish + confirm, NACK, "
            f"TTL={RETRY_TTL_MS}ms redelivery ({retry_delay:.2f}s), confirmed DLQ, ACK"
        )
        print(f"Synthetic topology namespace: {prefix}")
        print("No application queue was used; this run leaves its unique queues empty and deletes nothing.")
    finally:
        await connection.close()


if __name__ == "__main__":
    asyncio.run(validate())
