from __future__ import annotations

import json
import logging

import aio_pika
from pydantic import ValidationError

from app.core.config import Settings
from app.integration.handler import AgentRequestHandler
from app.integration.models import AgentExecutionRequestEvent, AgentResumeRequestEvent

logger = logging.getLogger(__name__)


class RabbitMqWorker:
    def __init__(
        self,
        *,
        settings: Settings,
        handler: AgentRequestHandler,
    ) -> None:
        self.settings = settings
        self.handler = handler
        self.connection: aio_pika.abc.AbstractRobustConnection | None = None
        self.channel: aio_pika.abc.AbstractRobustChannel | None = None
        self.exchange: aio_pika.abc.AbstractRobustExchange | None = None

    async def start(self) -> None:
        self.connection = await aio_pika.connect_robust(
            host=self.settings.rabbitmq_host,
            port=self.settings.rabbitmq_port,
            login=self.settings.rabbitmq_username,
            password=self.settings.rabbitmq_password,
            virtualhost=self.settings.rabbitmq_virtual_host,
        )
        self.channel = await self.connection.channel()
        await self.channel.set_qos(prefetch_count=self.settings.rabbitmq_prefetch_count)
        self.exchange = await self.channel.declare_exchange(
            self.settings.rabbitmq_exchange,
            aio_pika.ExchangeType.TOPIC,
            durable=True,
        )
        queue = await self.channel.declare_queue(
            self.settings.agent_request_queue,
            durable=True,
        )
        await queue.bind(
            self.exchange,
            routing_key=self.settings.agent_request_routing_key,
        )
        await queue.consume(self._consume)
        logger.info(
            "RabbitMQ Agent consumer started: queue=%s",
            self.settings.agent_request_queue,
        )

    async def close(self) -> None:
        if self.connection is not None and not self.connection.is_closed:
            await self.connection.close()

    async def _consume(
        self,
        message: aio_pika.abc.AbstractIncomingMessage,
    ) -> None:
        try:
            envelope = json.loads(message.body)
            if envelope.get("eventType") == "AUDIT_AGENT_REQUESTED":
                request = AgentExecutionRequestEvent.model_validate(envelope)
            elif envelope.get("eventType") == "AUDIT_AGENT_RESUME_REQUESTED":
                request = AgentResumeRequestEvent.model_validate(envelope)
            else:
                raise ValueError("Unsupported Agent command event type")
        except (ValidationError, ValueError, json.JSONDecodeError):
            logger.exception("Rejecting invalid Agent request message")
            await message.reject(requeue=False)
            return

        async with message.process(requeue=True):
            if isinstance(request, AgentResumeRequestEvent):
                result = await self.handler.handle_resume(request)
            else:
                result = await self.handler.handle(request)
            if self.exchange is None:  # pragma: no cover - lifecycle invariant
                raise RuntimeError("RabbitMQ exchange is not initialized")
            await self.exchange.publish(
                aio_pika.Message(
                    body=result.model_dump_json(by_alias=True).encode("utf-8"),
                    content_type="application/json",
                    content_encoding="utf-8",
                    delivery_mode=aio_pika.DeliveryMode.PERSISTENT,
                    message_id=result.message_id,
                    correlation_id=result.correlation_id,
                    type=result.event_type,
                ),
                routing_key=self.settings.agent_result_routing_key,
            )
