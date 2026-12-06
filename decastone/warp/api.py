"""Cloudflare WARP (Cloudflare One) registration API client.

Reverse engineered from the official 1.1.1.1 Android app's traffic and
cross-checked against wgcf (ViRb3) and warp-plus (bepass-org):

* Base URL:      ``https://api.cloudflareclient.com/v0a5641``
* Auth:          ``Authorization: Bearer <device token>`` after registration
* Fingerprint:   ``User-Agent: 1.1.1.1/6.38.9-5641 (Android 16.0.0)`` and
                 ``CF-Client-Version: a-6.38.9-5641``

Endpoints used (see docs/RE-ANALYSIS.md):

* ``POST   /reg``                       — register device (returns identity)
* ``GET    /reg/{id}``                  — fetch device
* ``PATCH  /reg/{id}``                  — update device (e.g. public key)
* ``GET    /reg/{id}/account``          — fetch account (quota, license…)
* ``POST   /reg/{id}/account/license``  — attach a WARP+ license key
* ``GET    /reg/{id}/account/devices``  — bound devices
* ``GET    /client_config``             — client feature flags
"""

from __future__ import annotations

from typing import Any

import requests

from decastone.warp.crypto import generate_keypair, iso_timestamp, random_install_id
from decastone.warp.models import Registration, WarpAccount

API_URL = "https://api.cloudflareclient.com"
API_VERSION = "v0a5641"

DEFAULT_HEADERS = {
    "User-Agent": "1.1.1.1/6.38.9-5641 (Android 16.0.0)",
    "CF-Client-Version": "a-6.38.9-5641",
    "Content-Type": "application/json; charset=UTF-8",
}


class WarpAPIError(RuntimeError):
    def __init__(self, status: int, message: str):
        super().__init__(f"WARP API error {status}: {message}")
        self.status = status
        self.message = message


class WarpAPI:
    """Thin client for the WARP registration API."""

    def __init__(
        self,
        token: str | None = None,
        base_url: str = API_URL,
        api_version: str = API_VERSION,
        session: requests.Session | None = None,
        timeout: float = 30.0,
    ):
        self.base_url = base_url.rstrip("/")
        self.api_version = api_version
        self.timeout = timeout
        self.session = session or requests.Session()
        self.token = token

    # -- plumbing -----------------------------------------------------------

    def _url(self, path: str) -> str:
        return f"{self.base_url}/{self.api_version}/{path.lstrip('/')}"

    def _headers(self, auth: bool = True) -> dict[str, str]:
        headers = dict(DEFAULT_HEADERS)
        if auth and self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        return headers

    def _request(self, method: str, path: str, *, auth: bool = True, json_body: dict | None = None) -> Any:
        resp = self.session.request(
            method,
            self._url(path),
            headers=self._headers(auth=auth),
            json=json_body,
            timeout=self.timeout,
        )
        if resp.status_code >= 400:
            raise WarpAPIError(resp.status_code, resp.text[:500])
        if not resp.content:
            return {}
        return resp.json()

    # -- registration -------------------------------------------------------

    def register(
        self,
        public_key: str,
        model: str = "PC",
        install_id: str | None = None,
        tunnel_type: str = "wireguard",
        key_type: str = "curve25519",
    ) -> Registration:
        """Register a new WARP device around an already generated key pair.

        The request body is the union of what the Android app (wgcf's OpenAPI
        schema) and warp-plus send — the server ignores unknown fields, and
        older/newer deployments require different subsets.
        """
        private_key = ""  # caller keeps it; see register_new()
        body = {
            "install_id": install_id or "",
            "fcm_token": "",
            "tos": iso_timestamp(),
            "key": public_key,
            "type": "Android",
            "model": model,
            "locale": "en_US",
            "warp_enabled": True,
            "serial_number": "",
            "os_version": "16.0.0",
            "key_type": key_type,
            "tunnel_type": tunnel_type,
        }
        data = self._request("POST", "reg", auth=False, json_body=body)
        reg = Registration.from_api(data, private_key=private_key, public_key=public_key)
        self.token = reg.token
        return reg

    def register_new(self, model: str = "PC", tunnel_type: str = "wireguard") -> Registration:
        """Generate a fresh key pair and register it in one step."""
        keys = generate_keypair()
        body = {
            "install_id": random_install_id(),
            "fcm_token": "",
            "tos": iso_timestamp(),
            "key": keys.public_key,
            "type": "Android",
            "model": model,
            "locale": "en_US",
            "warp_enabled": True,
            "serial_number": "",
            "os_version": "16.0.0",
            "key_type": "curve25519",
            "tunnel_type": tunnel_type,
        }
        data = self._request("POST", "reg", auth=False, json_body=body)
        reg = Registration.from_api(data, private_key=keys.private_key, public_key=keys.public_key)
        self.token = reg.token
        return reg

    # -- device / account management ---------------------------------------

    def get_device(self, device_id: str) -> dict[str, Any]:
        return self._request("GET", f"reg/{device_id}")

    def update_device(self, device_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        return self._request("PATCH", f"reg/{device_id}", json_body=payload)

    def get_account(self, device_id: str) -> WarpAccount:
        data = self._request("GET", f"reg/{device_id}/account")
        return WarpAccount.from_api(data)

    def set_license(self, device_id: str, license_key: str) -> WarpAccount:
        """Attach a WARP+ license (``POST .../account/license``)."""
        data = self._request(
            "POST",
            f"reg/{device_id}/account/license",
            json_body={"license": license_key},
        )
        return WarpAccount.from_api(data)

    def update_account(self, device_id: str, payload: dict[str, Any]) -> WarpAccount:
        data = self._request("PUT", f"reg/{device_id}/account", json_body=payload)
        return WarpAccount.from_api(data)

    def get_bound_devices(self, device_id: str) -> list[dict[str, Any]]:
        data = self._request("GET", f"reg/{device_id}/account/devices")
        return list(data or [])

    def client_config(self) -> dict[str, Any]:
        return self._request("GET", "client_config", auth=False)
