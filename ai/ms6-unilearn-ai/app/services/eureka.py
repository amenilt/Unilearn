import logging

from py_eureka_client.eureka_client import EurekaClient

from app.core.config import Settings

logger = logging.getLogger(__name__)


class EurekaRegistration:
    def __init__(self, settings: Settings) -> None:
        self._settings = settings
        self._client: EurekaClient | None = None

    async def start(self) -> None:
        if self._settings.eureka_server_url is None:
            logger.info("Eureka registration is disabled")
            return

        instance_port = self._settings.eureka_instance_port or self._settings.port
        instance_url = f"http://{self._settings.eureka_instance_host}:{instance_port}"
        client = EurekaClient(
            eureka_server=str(self._settings.eureka_server_url),
            app_name="MS6-AI",
            should_discover=False,
            instance_host=self._settings.eureka_instance_host,
            instance_port=instance_port,
            health_check_url=f"{instance_url}/health",
        )
        await client.start()
        self._client = client
        logger.info(
            "Registered MS6-AI with Eureka at %s",
            self._settings.eureka_server_url,
        )

    async def stop(self) -> None:
        if self._client is not None:
            await self._client.stop()
            self._client = None
            logger.info("Deregistered MS6-AI from Eureka")
