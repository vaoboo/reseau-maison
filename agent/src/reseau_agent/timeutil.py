from datetime import datetime, timezone


def to_iso(dt: datetime) -> str:
    """UTC, seconds precision, trailing Z (microseconds truncated); fixed width, so lexical == chronological."""
    if dt.tzinfo is None:
        raise ValueError("datetime must be timezone-aware")
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def from_iso(s: str) -> datetime:
    """Parse the v2 format (...Z) or the v1 format (...ffffff+00:00); returns an aware UTC datetime."""
    if s.endswith("Z"):
        s = s[:-1] + "+00:00"
    dt = datetime.fromisoformat(s)
    if dt.tzinfo is None:
        raise ValueError(f"timestamp without timezone: {s!r}")
    return dt.astimezone(timezone.utc)
