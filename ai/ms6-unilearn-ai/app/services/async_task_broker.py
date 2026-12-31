import asyncio
import logging

import aio_pika
from aio_pika import DeliveryMode, ExchangeType, Message
from aio_pika.exceptions import AMQPException
from pamqp.commands import Basic
from pydantic import ValidationError

from app.core.config import Settings
from app.schemas.async_analysis import AsyncAnalysisTaskMessage
from app.services.async_analysis_processor import (
    AsyncAnalysisProcessor,
    InvalidAsyncTask,
)

logger = logging.getLogger(__name__)


class RabbitMQUnavailable(Exception):
    pass


class AsyncTaskBroker:
    TASK_EXCHANGE = "unilearn.ms6.tasks"
    RETRY_EXCHANGE = "unilearn.ms6.tasks.retry"
    DEAD_LETTER_EXCHANGE = "unilearn.ms6.tasks.dlx"
    TASK_QUEUE = "unilearn.ms6.analysis.tasks"
    RETRY_QUEUE = "unilearn.ms6.analysis.tasks.retry"
    DEAD_LETTER_QUEUE = "unilearn.ms6.analysis.tasks.dlq"
    TASK_ROUTING_KEY = "analysis.task"
    RETRY_ROUTING_KEY = "analysis.task.retry"
    DEAD_LETTER_ROUTING_KEY = "analysis.task.failed"

    def __init__(
        self,
        settings: Settings,
        processor: AsyncAnalysisProcessor,
    ) -> None:
        self._settings = settings
        self._processor = processor
        self._connection = None
        self._channel = None
        self._task_exchange = None
        self._dead_letter_exchange = None
        self._task_queue = None
        self._consumer_tag: str | None = None

    @property
    def is_connected(self) -> bool:
        return (
            self._connection is not None
            and not self._connection.is_closed
            and self._channel is not None
            and not self._channel.is_closed
        )

    async def start(self) -> None:
        if self._settings.rabbitmq_host is None:
            logger.info("MS6 RabbitMQ task processing is disabled")
            return

        if self._settings.rabbitmq_password is None:
            raise ValueError(
                "MS6_RABBITMQ_PASSWORD is required when RabbitMQ is configured"
            )
        self._connection = await aio_pika.connect_robust(
            host=self._settings.rabbitmq_host,
            port=self._settings.rabbitmq_port,
            login=self._settings.rabbitmq_user,
            password=self._settings.rabbitmq_password.get_secret_value(),
            virtualhost=self._settings.rabbitmq_virtual_host,
            timeout=5,
        )
        self._channel = await self._connection.channel(publisher_confirms=True)
        await self._channel.set_qos(prefetch_count=1)

        self._task_exchange = await self._channel.declare_exchange(
            self.TASK_EXCHANGE,
            ExchangeType.DIRECT,
            durable=True,
        )
        retry_exchange = await self._channel.declare_exchange(
            self.RETRY_EXCHANGE,
            ExchangeType.DIRECT,
            durable=True,
        )
        self._dead_letter_exchange = await self._channel.declare_exchange(
            self.DEAD_LETTER_EXCHANGE,
            ExchangeType.DIRECT,
            durable=True,
        )

        self._task_queue = await self._channel.declare_queue(
            self.TASK_QUEUE,
            durable=True,
            arguments={
                "x-dead-letter-exchange": self.RETRY_EXCHANGE,
                "x-dead-letter-routing-key": self.RETRY_ROUTING_KEY,
            },
        )
        await self._task_queue.bind(
            self._task_exchange,
            routing_key=self.TASK_ROUTING_KEY,
        )

        retry_queue = await self._channel.declare_queue(
            self.RETRY_QUEUE,
            durable=True,
            arguments={
                "x-message-ttl": self._settings.rabbitmq_retry_delay_ms,
                "x-dead-letter-exchange": self.TASK_EXCHANGE,
                "x-dead-letter-routing-key": self.TASK_ROUTING_KEY,
            },
        )
        await retry_queue.bind(
            retry_exchange,
            routing_key=self.RETRY_ROUTING_KEY,
        )

        dead_letter_queue = await self._channel.declare_queue(
            self.DEAD_LETTER_QUEUE,
            durable=True,
        )
        await dead_letter_queue.bind(
            self._dead_letter_exchange,
            routing_key=self.DEAD_LETTER_ROUTING_KEY,
        )
        self._consumer_tag = await self._task_queue.consume(self._on_message)
        logger.info("MS6 RabbitMQ task consumer started")

    async def stop(self) -> None:
        if self._task_queue is not None and self._consumer_tag is not None:
            await self._task_queue.cancel(self._consumer_tag)
            self._consumer_tag = None
        if self._channel is not None and not self._channel.is_closed:
            await self._channel.close()
        if self._connection is not None and not self._connection.is_closed:
            await self._connection.close()
        self._channel = None
        self._connection = None
        self._task_exchange = None
        self._dead_letter_exchange = None
        self._task_queue = None

    async def publish(self, task: AsyncAnalysisTaskMessage) -> None:
        if not self.is_connected or self._task_exchange is None:
            raise RabbitMQUnavailable
        message = Message(
            body=task.model_dump_json(by_alias=True).encode(),
            content_type="application/json",
            delivery_mode=DeliveryMode.PERSISTENT,
            message_id=task.task_id,
            headers={"schemaVersion": task.schema_version},
        )
        try:
            confirmation = await self._task_exchange.publish(
                message,
                routing_key=self.TASK_ROUTING_KEY,
                mandatory=True,
                timeout=5,
            )
        except (AMQPException, OSError, TimeoutError) as error:
            raise RabbitMQUnavailable from error
        if not isinstance(confirmation, Basic.Ack):
            raise RabbitMQUnavailable

    async def _on_message(self, message: aio_pika.abc.AbstractIncomingMessage) -> None:
        try:
            task_message = AsyncAnalysisTaskMessage.model_validate_json(message.body)
        except ValidationError:
            await self._send_to_dead_letter(message, "invalid_message")
            return

        if self._retry_count(message) >= self._settings.rabbitmq_max_attempts:
            try:
                self._processor.fail(task_message, "processing_retries_exhausted")
            except InvalidAsyncTask:
                # A structurally valid message may outlive its database task.
                # It still needs a terminal route after the retry budget is used.
                logger.warning(
                    "Async analysis task %s has no matching persisted task",
                    task_message.task_id,
                )
                await self._send_to_dead_letter(message, "invalid_task")
                return
            await self._send_to_dead_letter(
                message,
                "processing_retries_exhausted",
            )
            return

        try:
            await asyncio.to_thread(self._processor.process, task_message)
        except InvalidAsyncTask:
            try:
                self._processor.fail(task_message, "invalid_task")
            except InvalidAsyncTask:
                # A well-formed message can still refer to a missing or
                # mismatched database task. It cannot be marked failed, but it
                # must not remain unacked and loop forever; route it to the DLQ.
                logger.warning(
                    "Async analysis task %s has no matching persisted task",
                    task_message.task_id,
                )
            await self._send_to_dead_letter(message, "invalid_task")
        except Exception as error:
            logger.warning(
                "Async analysis task %s failed and will be retried (%s)",
                task_message.task_id,
                type(error).__name__,
            )
            await message.nack(requeue=False)
        else:
            await message.ack()

    async def _send_to_dead_letter(
        self,
        message: aio_pika.abc.AbstractIncomingMessage,
        failure_reason: str,
    ) -> None:
        if self._dead_letter_exchange is None:
            raise RabbitMQUnavailable
        dead_letter = Message(
            body=message.body,
            content_type=message.content_type or "application/json",
            delivery_mode=DeliveryMode.PERSISTENT,
            message_id=message.message_id,
            headers={"failureReason": failure_reason},
        )
        try:
            confirmation = await self._dead_letter_exchange.publish(
                dead_letter,
                routing_key=self.DEAD_LETTER_ROUTING_KEY,
                mandatory=True,
                timeout=5,
            )
        except (AMQPException, OSError, TimeoutError) as error:
            logger.error(
                "Could not route a failed MS6 task to the dead-letter queue (%s)",
                type(error).__name__,
            )
            await message.nack(requeue=True)
            return
        if not isinstance(confirmation, Basic.Ack):
            await message.nack(requeue=True)
            return
        await message.ack()

    def _retry_count(self, message: aio_pika.abc.AbstractIncomingMessage) -> int:
        deaths = (message.headers or {}).get("x-death", [])
        if not isinstance(deaths, list):
            return 0
        for death in deaths:
            if isinstance(death, dict) and death.get("queue") == self.TASK_QUEUE:
                try:
                    return int(death.get("count", 0))
                except (TypeError, ValueError):
                    return 0
        return 0
