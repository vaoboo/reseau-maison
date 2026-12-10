from datetime import datetime

import httpx

from reseau_agent.models import CheckResult


class HaUnreachable(Exception):
    def __init__(self, message: str = "", status_code: int | None = None) -> None:
        super().__init__(message)
        self.status_code = status_code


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
            states = response.json()
        except httpx.HTTPStatusError as exc:
            raise HaUnreachable(str(exc), exc.response.status_code) from exc
        except (httpx.HTTPError, ValueError) as exc:
            raise HaUnreachable(str(exc)) from exc
        if not isinstance(states, list):
            raise HaUnreachable("réponse inattendue : liste attendue")
        return states

    async def check(self, now: datetime) -> CheckResult:
        try:
            states = await self.fetch_states()
        except HaUnreachable as exc:
            self.last_states = None
            if exc.status_code in (401, 403):
                detail = f"jeton refusé ({exc.status_code})"
            else:
                detail = "injoignable"
            return CheckResult("home_assistant", False, detail, {}, now)
        self.last_states = states
        return CheckResult("home_assistant", True, None, {"entities": len(states)}, now)
