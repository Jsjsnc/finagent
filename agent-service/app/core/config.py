from decimal import Decimal
from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    app_name: str = "finagent-agent-service"
    app_version: str = "0.1.0"
    app_env: str = "development"
    api_prefix: str = "/api/v1"
    java_service_base_url: str = "http://localhost:8080"
    internal_service_token: str = "development_internal_service_token_change_me"
    rabbitmq_enabled: bool = False
    rabbitmq_host: str = "localhost"
    rabbitmq_port: int = 5672
    rabbitmq_username: str = "finagent"
    rabbitmq_password: str = "change_me"
    rabbitmq_virtual_host: str = "/"
    rabbitmq_exchange: str = "finagent.audit"
    agent_request_queue: str = "finagent.agent.requests"
    agent_request_routing_key: str = "audit.agent.requested.v1"
    agent_result_routing_key: str = "audit.agent.result.v1"
    rabbitmq_prefetch_count: int = 1
    llm_provider: str = "mock"
    llm_api_key: str = ""
    llm_base_url: str = ""
    llm_model: str = ""
    policy_root: str = "./app/resources/policies"
    max_excel_size_bytes: int = 10 * 1024 * 1024
    max_excel_rows: int = 20_000
    high_amount_threshold: Decimal = Decimal("10000.00")
    default_currency: str = "CNY"
    agent_storage_root: str = "./storage/agent"
    agent_checkpoint_db: str = "./storage/agent/checkpoints.sqlite3"
    agent_max_retries: int = 2

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


@lru_cache
def get_settings() -> Settings:
    return Settings()
