"""Run with scripts/test/requirements-contract.txt installed."""
import json
from pathlib import Path

import yaml
from jsonschema import Draft202012Validator, FormatChecker
from openapi_spec_validator import validate

ROOT = Path(__file__).resolve().parent
BASE = ROOT / "../../contracts/openapi/hanok-stamps.openapi.yaml"
if not BASE.exists():
    BASE = ROOT / BASE.name
current = yaml.safe_load(BASE.read_text())

fixtures = json.loads((ROOT / "examples.json").read_text())


def check(spec, schema, value):
    root = {"components": spec["components"], **schema}
    Draft202012Validator(root, format_checker=FormatChecker()).validate(value)


def verify():
    spec = current
    validate(spec)
    for path in spec["paths"].values():
        for op in path.values():
            parts = [op.get("requestBody", {}), *op["responses"].values()]
            for part in parts:
                media = part.get("content", {}).get("application/json", {})
                for example in media.get("examples", {}).values():
                    check(spec, media["schema"], example["value"])
    for key, model in {
        "catalog": "StampCatalogResponse", "book": "StampBookResponse",
        "created": "CheckInResponse", "duplicate": "CheckInResponse",
        "before": "Progress", "available": "Progress", "claimed": "Progress"
    }.items():
        check(current,
              {"$ref": "#/components/schemas/" + model}, fixtures[key])
    assets = json.loads((ROOT / "assets.example.json").read_text())["assets"]
    codes = {row["code"] for row in fixtures["catalog"]["stamps"]}
    gifts = {row["code"] for row in fixtures["claimed"]["rewards"]}
    assert len(codes) == 12 and len(gifts) == 3 and codes | gifts == set(assets)
    assert codes == {row["code"] for row in fixtures["book"]["stamps"]}
    assert fixtures["created"]["summary"] == fixtures["duplicate"]["summary"]
    assert not fixtures["duplicate"]["newAwards"]
    assert not fixtures["before"]["creditedToday"]
    for key in ("before", "available", "claimed"):
        for reward in fixtures[key]["rewards"]:
            assert (reward["state"] == "LOCKED") == (reward["requiredDays"] > fixtures[key]["visitDays"])
            assert (reward["state"] == "CLAIMED") == bool(reward["claimedAt"])
            assert not reward["equipped"] or (reward["claimedAt"] and reward["slot"] != "POSTCARD")
    print("OpenAPI 1.4, embedded examples, 7 fixtures, 15 asset keys OK")


if __name__ == "__main__":
    verify()
