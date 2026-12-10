from datetime import datetime

import httpx

from reseau_agent.models import CheckResult


class HaUnreachable(Exception):
    pass


class HomeAssistantClient:
    def __init__(self, base_url: str, token: str, http: httpx.AsyncClient) -> None:
        self._base_url = base_url.rstrip("/")
        self._token = token
        self._http = http
        self.last_states: list[dict] | None = None

    async def fetch_states(self) -> list[dict]:
        try:
            response = await self._http.get(
                f"{self._base_url}/api/states",
                headers={"Authorization": f"Bearer {self._token}"},
            )
            response.raise_for_status()
            return response.json()
        except (httpx.HTTPError, ValueError) as exc:
            raise HaUnreachable(str(exc)) from exc

    async def check(self, now: datetime) -> CheckResult:
        try:
            states = await self.fetch_states()
        except HaUnreachable:
            self.last_states = None
            return CheckResult("home_assistant", False, "injoignable", {}, now)
        self.last_states = states
        return CheckResult("home_assistant", True, None, {"entities": len(states)}, now)
