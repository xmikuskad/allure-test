import json
from pathlib import Path

results_dir = Path("target/allure-results")
results = [json.loads(p.read_text(encoding="utf-8")) for p in results_dir.glob("*-result.json")]
assert len(results) == 2 and all(r["status"] == "passed" for r in results), results
results.sort(key=lambda r: r["name"])
for i, result in enumerate(results):
    assert [s["status"] for s in result["steps"]] == ["passed"] * 3, result
    [attachment] = result["steps"][-1]["attachments"]
    comparison = (results_dir / attachment["source"]).read_text(encoding="utf-8")
    assert attachment["type"] == "text/html" and "HTTP 202 ACCEPTED" in comparison
    if i == 0:
        assert all(cell in comparison for cell in ["<td>SK</td>", "<td>CZ</td>", "<td>LOCAL</td>", "<td>SEPA</td>"])
    else:
        assert "sa nezmenil" in comparison and "<table>" not in comparison
html = Path("public/index.html").read_bytes()
assert len(html) > 10_000 and b"<html" in html.lower()
print("Verified two passing Allure scenarios, both comparison attachments and the generated HTML.")
