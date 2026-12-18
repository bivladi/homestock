"""Endpoints for the local and CI profiles only. Phase 2 replaces them (spec 3.5)."""

import asyncio
import logging
from collections.abc import AsyncGenerator
from typing import Annotated, Any

from fastapi import APIRouter, Depends, HTTPException, Query, Request
from fastapi.responses import StreamingResponse

from homestock_agent.core_client import CoreClient, CoreUnavailableError
from homestock_agent.tokens import Caller, require_caller

log = logging.getLogger(__name__)
router = APIRouter(prefix="/api/agent")


@router.get("/whoami")
async def whoami(request: Request, caller: Annotated[Caller, Depends(require_caller)]) -> Any:
    """What Java says about the user, asked by the agent on the user's behalf."""
    core: CoreClient = request.app.state.core_client
    try:
        return await core.me(caller.token)
    except CoreUnavailableError as error:
        log.warning("whoami failed: %s", error)
        raise HTTPException(502, "Java could not be asked") from error


@router.get("/stream-check", dependencies=[Depends(require_caller)])
async def stream_check(
    count: Annotated[int, Query(ge=1, le=600)] = 20,
    interval: Annotated[float, Query(ge=0.1, le=2.0)] = 0.5,
) -> StreamingResponse:
    """Numbered events at a steady pace, to check that answers stream through the BFF."""
    return StreamingResponse(
        ticks(count, interval),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache"},
    )


async def ticks(count: int, interval: float) -> AsyncGenerator[str]:
    sent = 0
    try:
        for number in range(count):
            if number:
                await asyncio.sleep(interval)
            sent += 1
            yield f"id: {number}\nevent: tick\ndata: {number}\n\n"
    finally:
        if sent < count:
            # The end-to-end tests look for this line.
            log.info("stream-check cancelled after %d events", sent)
