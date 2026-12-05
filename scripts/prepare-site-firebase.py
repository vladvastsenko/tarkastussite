"""Write the provided client configuration only after matching the Site project and signing SHA-1."""
import json
import os
from pathlib import Path

raw = os.environ.get("SITE_GOOGLE_SERVICES_JSON", "")
if not raw:
    raise SystemExit("SITE_GOOGLE_SERVICES_JSON is missing")
try:
    config = json.loads(raw)
    assert config["project_info"]["project_id"] == "tarkastus-site"
    assert config["project_info"]["project_number"] == "351965658106"
    clients = [c for c in config["client"] if c["client_info"]["android_client_info"]["package_name"] == "fi.vladi.tarkastussite"]
    assert len(clients) == 1
    client = clients[0]
    assert client["client_info"]["mobilesdk_app_id"] == "1:351965658106:android:16049618408b8c30e24243"
    assert any(o["client_type"] == 1 and o["android_info"]["package_name"] == "fi.vladi.tarkastussite" and o["android_info"]["certificate_hash"].lower() == "89a80aa9907ffb52eca48a14ea659ac52e823077" for o in client["oauth_client"])
    assert any(o["client_type"] == 3 and o["client_id"].endswith(".apps.googleusercontent.com") for o in client["oauth_client"])
    assert any(k["current_key"] for k in client["api_key"])
except Exception:
    raise SystemExit("Firebase configuration does not match Site project, OAuth or signing certificate") from None
path = Path("app/google-services.json")
path.write_text(raw, encoding="utf-8")
path.chmod(0o600)
print("Site Firebase project/package/OAuth validated")
